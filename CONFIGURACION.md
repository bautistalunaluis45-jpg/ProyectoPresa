# Proyecto Presa Inteligente — Datos de configuración

## Base de datos MySQL

| Dato | Valor |
| --- | --- |
| Servidor | localhost |
| Puerto | 3306 |
| Base de datos | presa_db |
| Tabla | lecturas |
| Usuario de la aplicación | presa |
| Contraseña | Presa_2026 |
| Versión de MySQL | 8.4.13 |

El usuario `root` de MySQL conserva su contraseña propia (no se documenta aquí).
Python y Java se conectan con el usuario `presa`.

Para entrar a la base de datos desde la terminal:

```bash
mysql -u presa -p presa_db
```

Para recrear la base de datos desde cero:

```bash
mysql -u root -p < presa.sql
```

## ESP32

| Dato | Valor |
| --- | --- |
| Placa en Arduino IDE | ESP32 Dev Module / ESP32 Dev Board (esp32 by Espressif 4.0.0) |
| Puerto serial | /dev/ttyUSB0 |
| Velocidad serial | 115200 baud |
| Página web | La IP aparece en el Serial Monitor al arrancar (`# Pagina web: http://...`) |
| Zona horaria | UTC-7 (Sinaloa, sin horario de verano) |

### Pines

| Componente | Pin |
| --- | --- |
| HC-SR04 Trig | GPIO 5 |
| HC-SR04 Echo (con divisor 1 kΩ / 2 kΩ) | GPIO 18 |
| DS18B20 datos (pull-up 4.7 kΩ a 3V3) | GPIO 4 |
| Relé de la bomba | GPIO 26 |
| LED de alarma de nivel | GPIO 25 |
| LED de alarma de temperatura | GPIO 27 |

### Formato de cada lectura enviada por serial

```
fecha,nivel,temperatura,estadoNivel,estadoTemp
2026-12-03 13:32:12,8.5,24.9,NORMAL,TEMP_OK
```

Las líneas que empiezan con `#` son mensajes informativos y no son lecturas.
