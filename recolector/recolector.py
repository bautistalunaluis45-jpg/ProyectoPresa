"""
Proyecto Presa Inteligente - Sistemas Empotrados
Subsistema de recolección de datos (Python)

Recibe por el puerto serial las lecturas que envía el ESP32 y
guarda cada una en la base de datos MySQL local (tabla lecturas).

Formato de cada lectura:
    fecha,nivel,temperatura,estadoNivel,estadoTemp
    2026-12-03 13:32:12,8.5,24.9,NORMAL,TEMP_OK

Las líneas que empiezan con '#', las de arranque del ESP32 y las
que llegan antes de sincronizar la hora ('sin-hora') se ignoran.

Uso:
    python recolector.py
Detener: Ctrl + C
"""

import time
from datetime import datetime

import serial
import mysql.connector
from mysql.connector import Error as MySQLError

# ---------------- Configuración ----------------
PUERTO_SERIAL = "/dev/ttyUSB0"
VELOCIDAD = 115200

DB_CONFIG = {
    "host": "localhost",
    "port": 3306,
    "user": "presa",
    "password": "Presa_2026",
    "database": "presa_db",
}

ESTADOS_NIVEL = {"NORMAL", "DESAGUE"}
ESTADOS_TEMP = {"TEMP_OK", "TEMP_ALTA"}

SQL_INSERTAR = (
    "INSERT INTO lecturas (fecha, nivel, temperatura, estado_nivel, estado_temp) "
    "VALUES (%s, %s, %s, %s, %s)"
)


# ---------------- Funciones ----------------
def conectar_bd():
    """Conecta a MySQL; reintenta hasta lograrlo."""
    while True:
        try:
            conexion = mysql.connector.connect(**DB_CONFIG)
            print("[BD] Conectado a MySQL (presa_db)")
            return conexion
        except MySQLError as e:
            print(f"[BD] No se pudo conectar: {e}. Reintentando en 3 s...")
            time.sleep(3)


def abrir_serial():
    """Abre el puerto serial; reintenta hasta lograrlo."""
    while True:
        try:
            puerto = serial.Serial(PUERTO_SERIAL, VELOCIDAD, timeout=2, dsrdtr=False, rtscts=False)
            puerto.dtr = False
            puerto.rts = False
            print(f"[SERIAL] Escuchando en {PUERTO_SERIAL} a {VELOCIDAD} baud")
            return puerto
        except serial.SerialException as e:
            print(f"[SERIAL] No se pudo abrir el puerto: {e}")
            print("         ¿Está conectado el ESP32 y cerrado el Serial Monitor? Reintentando en 3 s...")
            time.sleep(3)


def interpretar_linea(linea):
    """
    Convierte una línea del ESP32 en una tupla lista para insertar.
    Regresa None si la línea no es una lectura válida.
    """
    if not linea or linea.startswith("#") or linea.startswith("sin-hora"):
        return None

    partes = linea.split(",")
    if len(partes) != 5:
        return None

    fecha_txt, nivel_txt, temp_txt, estado_nivel, estado_temp = (p.strip() for p in partes)

    try:
        fecha = datetime.strptime(fecha_txt, "%Y-%m-%d %H:%M:%S")
        nivel = float(nivel_txt)
        temperatura = float(temp_txt)
    except ValueError:
        return None

    if estado_nivel not in ESTADOS_NIVEL or estado_temp not in ESTADOS_TEMP:
        return None

    return (fecha, nivel, temperatura, estado_nivel, estado_temp)


def guardar(conexion, datos):
    """Inserta una lectura; si se perdió la conexión, reconecta y reintenta."""
    try:
        cursor = conexion.cursor()
        cursor.execute(SQL_INSERTAR, datos)
        conexion.commit()
        cursor.close()
        return conexion
    except MySQLError as e:
        print(f"[BD] Error al guardar ({e}). Reconectando...")
        conexion = conectar_bd()
        cursor = conexion.cursor()
        cursor.execute(SQL_INSERTAR, datos)
        conexion.commit()
        cursor.close()
        return conexion


# ---------------- Programa principal ----------------
def main():
    print("=== Recolector de datos - Presa Inteligente ===")
    conexion = conectar_bd()
    puerto = abrir_serial()
    guardadas = 0

    try:
        while True:
            try:
                crudo = puerto.readline()
            except serial.SerialException:
                print("[SERIAL] Se perdió la conexión con el ESP32. Reintentando...")
                puerto.close()
                puerto = abrir_serial()
                continue

            linea = crudo.decode("utf-8", errors="ignore").strip()
            datos = interpretar_linea(linea)

            if datos is None:
                if linea:
                    print(f"[IGNORADA] {linea}")
                continue

            conexion = guardar(conexion, datos)
            guardadas += 1
            fecha, nivel, temp, est_nivel, est_temp = datos
            print(f"[{guardadas:>5}] {fecha}  nivel={nivel:5.1f} cm  "
                  f"temp={temp:5.1f} °C  {est_nivel:<8} {est_temp}")

    except KeyboardInterrupt:
        print(f"\nRecolector detenido. Lecturas guardadas en esta sesión: {guardadas}")
    finally:
        puerto.close()
        conexion.close()


if __name__ == "__main__":
    main()
