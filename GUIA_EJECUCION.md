# Presa Inteligente — Guía para armar y ejecutar el proyecto desde cero

Guía paso a paso para reconstruir el circuito, cargar el ESP32 y ejecutar los programas de la PC en **Fedora Linux**.

---

## 0. Qué se necesita

### Hardware

| Componente | Cantidad |
| --- | --- |
| ESP32 DevKit de 30 pines (ESP-WROOM-32, chip USB CH340) | 1 |
| Cable USB (que transmita datos, no solo carga) | 1 |
| Sensor ultrasónico HC-SR04 | 1 |
| Sensor de temperatura DS18B20 sumergible | 1 |
| LED rojo (alarma de nivel) | 1 |
| LED verde (alarma de temperatura) | 1 |
| Resistencias de 220 Ω | 2 |
| Resistencias de 1 kΩ | 3 |
| Resistencia de 4.7 kΩ | 1 |
| Protoboard | 1 |
| Cables jumper macho-macho y macho-hembra | varios |
| Recipiente para el agua (la "presa") | 1 |

### Archivos del proyecto

```
ProyectoPresa/
├── ProyectoPresa/            ← programa del ESP32
│   ├── ProyectoPresa.ino
│   └── data/
│       ├── index.html        ← página web (LittleFS)
│       └── style.css
├── recolector/
│   └── recolector.py         ← recolector de datos (Python)
├── presa-app/                ← aplicación de usuario (Java, NetBeans)
├── presa.sql                 ← script de la base de datos
├── circuito_presa.png        ← diagrama de conexiones
└── GUIA_EJECUCION.md         ← esta guía
```

---

## 1. Armar el circuito

Sigue el diagrama **`circuito_presa.png`**. Arma el circuito con el ESP32 **desconectado** del USB.

| Componente | Conexión |
| --- | --- |
| **HC-SR04 VCC** | Pin **VIN** del ESP32 (5 V) |
| **HC-SR04 GND** | **GND** |
| **HC-SR04 Trig** | Pin **D5** |
| **HC-SR04 Echo** | Resistencia de 1 kΩ → pin **D18**. Del pin D18, dos resistencias de 1 kΩ en serie hacia **GND** (divisor de voltaje 5 V → 3.3 V) |
| **DS18B20 rojo** | Pin **3V3** |
| **DS18B20 negro** | **GND** |
| **DS18B20 amarillo** | Pin **D4**, con una resistencia de **4.7 kΩ** entre D4 y **3V3** (pull-up) |
| **LED de nivel (rojo)** | **D25** → resistencia de 220 Ω → pata larga del LED; pata corta → **GND** |
| **LED de temperatura (verde)** | **D27** → resistencia de 220 Ω → pata larga del LED; pata corta → **GND** |

**Recomendaciones:**
- Todos los GND (ESP32, sensores, LEDs y divisor) van al mismo riel de la protoboard.
- El divisor de voltaje del Echo es **obligatorio**: el ESP32 no tolera 5 V en sus pines.
- La pull-up de 4.7 kΩ va **en paralelo** (entre D4 y 3V3), no en serie con el cable amarillo.
- Los cables del DS18B20 son delgados: conviene unirlos a la punta de un jumper para que hagan buen contacto en la protoboard.
- El ESP32 no cabe bien en una sola protoboard: conéctalo con jumpers macho-hembra o usa dos protoboards.
- El sensor ultrasónico va montado **arriba del recipiente**, apuntando hacia el agua.

---

## 2. Preparar la computadora (solo la primera vez)

### 2.1 Permisos del puerto USB

```bash
sudo usermod -a -G dialout $USER
rpm -q brltty && sudo dnf remove brltty    # quita un programa que bloquea el chip CH340
```

**Cierra sesión y vuelve a entrar.** Comprueba con `groups`: debe aparecer `dialout`.

Conecta el ESP32 y verifica que aparezca el puerto:

```bash
ls /dev/ttyUSB*        # debe mostrar /dev/ttyUSB0
```

### 2.2 Arduino IDE

1. Descarga **Arduino IDE 2.x (Linux AppImage 64 bits)** de arduino.cc/en/software.
2. Instala la dependencia y ábrelo:
   ```bash
   sudo dnf install fuse fuse-libs
   mkdir -p ~/Applications
   mv ~/Downloads/arduino-ide_*.AppImage ~/Applications/arduino-ide.AppImage
   chmod +x ~/Applications/arduino-ide.AppImage
   ~/Applications/arduino-ide.AppImage
   ```
3. **File → Preferences → Additional boards manager URLs:**
   ```
   https://espressif.github.io/arduino-esp32/package_esp32_index.json
   ```
4. **Boards Manager** → buscar `esp32` → instalar **esp32 by Espressif Systems**.
5. **Library Manager** → instalar:
   - **NoDelay**
   - **OneWire** (by Paul Stoffregen)
   - **DallasTemperature** (by Miles Burton)

### 2.3 Plugin para subir la página web (LittleFS)

```bash
mkdir -p ~/.arduinoIDE/plugins
curl -L -o ~/.arduinoIDE/plugins/arduino-littlefs-upload.vsix \
  $(curl -s https://api.github.com/repos/earlephilhower/arduino-littlefs-upload/releases/latest \
  | grep browser_download_url | grep vsix | cut -d '"' -f 4)
```

Reinicia el Arduino IDE. Con **Ctrl + Shift + P** debe aparecer *"Upload LittleFS to Pico/ESP8266/ESP32"*.

### 2.4 MySQL

```bash
sudo dnf install mysql-server
sudo systemctl enable --now mysqld
```

### 2.5 Python

```bash
cd ~/Documents/ProyectoPresa
python3 -m venv venv
source venv/bin/activate
pip install pyserial mysql-connector-python
```

### 2.6 Java y NetBeans

```bash
sudo dnf install java-21-openjdk-devel
flatpak install flathub org.apache.netbeans
```

---

## 3. Crear la base de datos (solo la primera vez)

```bash
cd ~/Documents/ProyectoPresa
mysql -u root -p < presa.sql
```

Esto crea:

| Dato | Valor |
| --- | --- |
| Base de datos | `presa_db` |
| Tabla | `lecturas` |
| Usuario de la aplicación | `presa` |
| Contraseña | `Presa_2026` |

Comprobar:

```bash
mysql -u presa -p presa_db
```
```sql
DESCRIBE lecturas;
exit
```

---

## 4. Cargar el programa al ESP32

1. Abre `ProyectoPresa/ProyectoPresa.ino` en el Arduino IDE.
2. Ajusta al inicio del código:
   - `WIFI_NOMBRE` y `WIFI_CLAVE`: red WiFi de **2.4 GHz** sin página de inicio de sesión (se recomienda el hotspot del celular).
   - `ALTURA_SENSOR`: distancia en cm del sensor ultrasónico al fondo del recipiente.
3. **Tools → Board → esp32 → ESP32 Dev Module** (en la versión 4.x aparece como *ESP32 Dev Board*).
4. **Tools → Port → /dev/ttyUSB0**.
5. **Cierra el Serial Monitor** y sube la página web: **Ctrl + Shift + P → Upload LittleFS to Pico/ESP8266/ESP32**.
6. Sube el programa con **Upload (→)**.
7. Abre el **Serial Monitor** a **115200 baud**. Al arrancar aparece la dirección de la página:
   ```
   # Pagina web: http://172.20.10.9
   ```
   Si no la alcanzas a ver, presiona el botón **EN** de la placa.

> Si la subida se queda en `Connecting.....`, mantén presionado el botón **BOOT** de la placa hasta que inicie la carga.

---

## 5. Usar la página web

Abre en el navegador la dirección que mostró el Serial Monitor, desde un dispositivo conectado a **la misma red** que el ESP32.

La página muestra cada segundo:
- Nivel del agua y temperatura de la última lectura, con su fecha y hora.
- Estado de nivel (normal / nivel alto) y estado de temperatura (normal / alta).
- Parámetros actuales: **nivel operativo** (`nivelOp`) y **temperatura máxima** (`tempMax`).

Desde el formulario se pueden modificar ambos parámetros. Se guardan en la memoria del ESP32 y se conservan aunque se desconecte.

### Comportamiento de los LEDs

| Situación | LED de nivel (rojo) | LED de temperatura (verde) |
| --- | --- | --- |
| Todo normal | Apagado | Apagado |
| Nivel > `nivelOp` | Parpadea; más rápido mientras más se rebase | — |
| Temperatura > `tempMax` | — | Parpadea; más rápido mientras más se rebase |

---

## 6. Ejecutar el recolector de datos (Python)

> **Cierra el Serial Monitor del Arduino IDE** antes de ejecutarlo: ambos no pueden usar el puerto a la vez.

```bash
cd ~/Documents/ProyectoPresa
source venv/bin/activate
cd recolector
python recolector.py
```

Salida esperada:

```
[BD] Conectado a MySQL (presa_db)
[SERIAL] Escuchando en /dev/ttyUSB0 a 115200 baud
[    1] 2026-12-03 13:58:50  nivel=  8.5 cm  temp= 25.4 °C  NORMAL   TEMP_OK
```

- Las líneas `[IGNORADA]` son mensajes de arranque del ESP32 o lecturas sin hora; es normal.
- Para detenerlo: **Ctrl + C**.
- Debe permanecer abierto mientras se quieran guardar datos.

---

## 7. Ejecutar la aplicación de usuario (Java)

### Desde NetBeans

1. **File → Open Project** → carpeta `presa-app`.
2. **Run Project (F6)**.

### Desde la terminal

1. En NetBeans: clic derecho al proyecto → **Clean and Build** (Shift + F11).
2. Ejecutar:
   ```bash
   cd ~/Documents/ProyectoPresa/presa-app
   java -jar target/presa-app-1.0.jar
   ```

La ventana permite elegir un periodo (**Desde / Hasta** o los botones *Última hora*, *Hoy*, *Últimos 7 días*) y muestra:
- Gráfica del **nivel del agua** en el tiempo.
- Gráfica de la **temperatura** en el tiempo.
- Gráfica del **porcentaje del tiempo en cada estado**.
- Resumen: número de lecturas, mínimo / máximo / promedio, y eventos de nivel alto y de temperatura alta.

---

## 8. Orden para una demostración

1. Conectar el ESP32 por USB y encender el hotspot.
2. Verificar que MySQL esté activo: `systemctl status mysqld`.
3. Ejecutar el recolector de Python (paso 6).
4. Abrir la página web y ajustar `nivelOp` y `tempMax`.
5. Provocar los eventos: subir el nivel del agua (o acercar la mano al sensor) y calentar la punta del DS18B20.
6. Abrir la aplicación de Java y consultar el periodo de la demostración.

---

## 9. Solución de problemas

| Problema | Solución |
| --- | --- |
| `Permission denied: /dev/ttyUSB0` | Falta el grupo `dialout` o no se cerró sesión después de agregarlo. |
| `Device or resource busy` | El Serial Monitor (u otro programa) está usando el puerto. Ciérralo. Ver quién lo usa: `fuser -v /dev/ttyUSB0` |
| No aparece `/dev/ttyUSB0` | Cambiar el cable USB (algunos solo cargan) o reconectar la placa. |
| Símbolos raros en el Serial Monitor | Poner la velocidad en **115200 baud**. |
| Se queda en `# Conectando a WiFi....` | Red incorrecta, apagada o de 5 GHz. Usar hotspot de 2.4 GHz. |
| Sensor ultrasónico: `Sin lectura` / nivel siempre 0 | Revisar VCC en VIN, GND, divisor del Echo y que Trig/Echo no estén invertidos. Nivel 0 también aparece si el sensor apunta a algo más lejos que `ALTURA_SENSOR`. |
| Temperatura `-127` | DS18B20 no detectado: revisar la pull-up de 4.7 kΩ (entre D4 y 3V3) y el contacto de los cables. |
| Python: `No module named 'mysql'` | No está activado el entorno virtual: `source ~/Documents/ProyectoPresa/venv/bin/activate` |
| MySQL: `Access denied for user 'presa'` | La contraseña es `Presa_2026` (P mayúscula). |
| Java no abre la ventana dentro de NetBeans (Flatpak) | Usar el aspecto Nimbus en `App.java` (ya incluido) o ejecutar el `.jar` desde la terminal. |
