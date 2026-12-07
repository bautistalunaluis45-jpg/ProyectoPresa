// =====================================================
//  Proyecto Presa Inteligente - Sistemas Empotrados
//
//  Máquina de estados del loop():
//  Lectura -> Eval. Nivel -> (Nivel Normal | Desagüe)
//  -> Eval. Temperatura -> (Temp Normal | Temp Alta)
//  -> Enviar a PC -> Lectura
//
//  Servidor web: página (LittleFS) que muestra el estado
//  y permite modificar nivelOp y tempMax.
// =====================================================
#include <WiFi.h>
#include <WebServer.h>
#include <LittleFS.h>
#include <Preferences.h>
#include <time.h>
#include <NoDelay.h>
#include <OneWire.h>
#include <DallasTemperature.h>

// ---------- WiFi ----------
const char* WIFI_NOMBRE = "iPhone";          // <-- cambia esto
const char* WIFI_CLAVE  = "fer123456";   // <-- cambia esto

// ---------- Pines ----------
const int PIN_TRIG      = 5;
const int PIN_ECHO      = 18;
const int PIN_TEMP      = 4;
const int PIN_BOMBA     = 26;  // bomba: HIGH = encendida (2N2222A -> IN del relé; o LED de prueba)
const int PIN_LED_NIVEL = 25;  // alarma de nivel
const int PIN_LED_TEMP  = 27;  // alarma de temperatura

// ---------- Calibración ----------
const float ALTURA_SENSOR = 20.0;           // cm del sensor al fondo (¡mídelo!)
const float NIVEL_MAX_PERMITIDO = ALTURA_SENSOR - 3.0;  // el sensor no mide a menos de ~3 cm

// ---------- Parámetros configurables (se guardan en flash) ----------
float nivelOp = 12.0;   // nivel operativo (cm)
float tempMax = 28.0;   // temperatura máxima (°C)

// ---------- Velocidad del parpadeo ----------
const int PARPADEO_LENTO  = 800;  // ms al rebasar apenas el parámetro
const int PARPADEO_RAPIDO = 100;  // ms como máxima velocidad
const int MS_POR_CM       = 150;  // aceleración por cm de exceso de nivel
const int MS_POR_GRADO    = 140;  // aceleración por °C de exceso de temperatura

// ---------- Objetos ----------
WebServer server(80);
Preferences prefs;
OneWire oneWire(PIN_TEMP);
DallasTemperature sensorTemp(&oneWire);
noDelay timerLectura(1000);                 // periodo de lectura T = 1 s
noDelay timerParpadeoNivel(PARPADEO_LENTO);
noDelay timerParpadeoTemp(PARPADEO_LENTO);

// ---------- Estados ----------
enum Estado { LECTURA, EVAL_NIVEL, NIVEL_NORMAL, DESAGUE,
              EVAL_TEMP, TEMP_NORMAL, TEMP_ALTA, ENVIAR_PC };
Estado estado = LECTURA;

// ---------- Última lectura (solo se conserva la última) ----------
float nivel = 0;
float temperatura = 0;
char  fechaLectura[20] = "sin-hora";
bool  desaguando = false;
bool  tempAlta = false;
bool  ledNivelOn = false;
bool  ledTempOn = false;

// =====================================================
//  Funciones de sensores
// =====================================================
float medirDistancia() {
  digitalWrite(PIN_TRIG, LOW);
  delayMicroseconds(2);
  digitalWrite(PIN_TRIG, HIGH);
  delayMicroseconds(10);
  digitalWrite(PIN_TRIG, LOW);
  long duracion = pulseIn(PIN_ECHO, HIGH, 30000);
  if (duracion == 0) return -1;
  return duracion * 0.0343 / 2;
}

float leerNivel() {
  float d = medirDistancia();
  if (d < 0) return nivel;                  // lectura fallida: conserva la anterior
  float n = ALTURA_SENSOR - d;
  return (n < 0) ? 0 : n;
}

void obtenerFecha(char* buffer, size_t tam) {
  struct tm t;
  if (getLocalTime(&t, 10)) {               // espera máx. 10 ms
    strftime(buffer, tam, "%Y-%m-%d %H:%M:%S", &t);
  } else {
    strncpy(buffer, "sin-hora", tam);
  }
}

// Más exceso = intervalo más corto = parpadeo más rápido
int calcularIntervalo(float exceso, int msPorUnidad) {
  int ms = PARPADEO_LENTO - (int)(exceso * msPorUnidad);
  return constrain(ms, PARPADEO_RAPIDO, PARPADEO_LENTO);
}

// =====================================================
//  Parámetros en memoria flash
// =====================================================
void cargarParametros() {
  prefs.begin("presa", true);
  nivelOp = prefs.getFloat("nivelOp", nivelOp);
  tempMax = prefs.getFloat("tempMax", tempMax);
  prefs.end();
}

void guardarParametros() {
  prefs.begin("presa", false);
  prefs.putFloat("nivelOp", nivelOp);
  prefs.putFloat("tempMax", tempMax);
  prefs.end();
}

// =====================================================
//  Servidor web
// =====================================================
void enviarError(const char* mensaje) {
  char json[160];
  snprintf(json, sizeof(json), "{\"ok\":false,\"error\":\"%s\"}", mensaje);
  server.send(400, "application/json", json);
}

// GET /api/estado -> última lectura y parámetros actuales
void handleEstado() {
  char json[320];
  snprintf(json, sizeof(json),
    "{\"fecha\":\"%s\",\"nivel\":%.1f,\"temperatura\":%.1f,"
    "\"desaguando\":%s,\"tempAlta\":%s,"
    "\"nivelOp\":%.1f,\"tempMax\":%.1f,\"nivelMaxPermitido\":%.1f}",
    fechaLectura, nivel, temperatura,
    desaguando ? "true" : "false", tempAlta ? "true" : "false",
    nivelOp, tempMax, NIVEL_MAX_PERMITIDO);
  server.send(200, "application/json", json);
}

// POST /api/parametros -> modificar nivelOp y tempMax
void handleParametros() {
  if (!server.hasArg("nivelOp") || !server.hasArg("tempMax")) {
    enviarError("Faltan datos");
    return;
  }
  float nuevoNivel = server.arg("nivelOp").toFloat();
  float nuevaTemp  = server.arg("tempMax").toFloat();

  if (nuevoNivel <= 0 || nuevoNivel > NIVEL_MAX_PERMITIDO) {
    char msg[80];
    snprintf(msg, sizeof(msg), "El nivel debe estar entre 0.1 y %.1f cm", NIVEL_MAX_PERMITIDO);
    enviarError(msg);
    return;
  }
  if (nuevaTemp < 0 || nuevaTemp > 80) {
    enviarError("La temperatura debe estar entre 0 y 80 grados");
    return;
  }

  nivelOp = nuevoNivel;
  tempMax = nuevaTemp;
  guardarParametros();
  server.send(200, "application/json", "{\"ok\":true}");
}

void iniciarServidor() {
  server.serveStatic("/", LittleFS, "/index.html");
  server.serveStatic("/style.css", LittleFS, "/style.css");
  server.on("/api/estado", HTTP_GET, handleEstado);
  server.on("/api/parametros", HTTP_POST, handleParametros);
  server.onNotFound([]() { server.send(404, "text/plain", "No encontrado"); });
  server.begin();
}

// =====================================================
//  setup
// =====================================================
void setup() {
  Serial.begin(115200);

  // Salidas en estado seguro
  pinMode(PIN_TRIG, OUTPUT);
  pinMode(PIN_ECHO, INPUT);
  pinMode(PIN_BOMBA, OUTPUT);
  pinMode(PIN_LED_NIVEL, OUTPUT);
  pinMode(PIN_LED_TEMP, OUTPUT);
  digitalWrite(PIN_BOMBA, LOW);
  digitalWrite(PIN_LED_NIVEL, LOW);
  digitalWrite(PIN_LED_TEMP, LOW);

  // Sensor de temperatura sin bloqueo
  sensorTemp.begin();
  sensorTemp.setWaitForConversion(false);
  sensorTemp.requestTemperatures();

  // Parámetros guardados
  cargarParametros();

  // Sistema de archivos con la página web
  if (!LittleFS.begin(true)) {
    Serial.println("# Error al montar LittleFS");
  }

  // WiFi (espera controlada con NoDelay, sin delay())
  WiFi.begin(WIFI_NOMBRE, WIFI_CLAVE);
  Serial.print("# Conectando a WiFi");
  noDelay timerPunto(500);
  while (WiFi.status() != WL_CONNECTED) {
    if (timerPunto.update()) Serial.print(".");
    yield();
  }
  Serial.println();
  Serial.print("# Pagina web: http://");
  Serial.println(WiFi.localIP());

  // Hora de Sinaloa (UTC-7, sin horario de verano)
  configTime(-7 * 3600, 0, "pool.ntp.org", "time.google.com");

  iniciarServidor();
}

// =====================================================
//  loop
// =====================================================
void loop() {
  // Atender la página web
  server.handleClient();

  // Actividades continuas (do/): parpadeos sin bloquear
  if (desaguando && timerParpadeoNivel.update()) {
    ledNivelOn = !ledNivelOn;
    digitalWrite(PIN_LED_NIVEL, ledNivelOn ? HIGH : LOW);
  }
  if (tempAlta && timerParpadeoTemp.update()) {
    ledTempOn = !ledTempOn;
    digitalWrite(PIN_LED_TEMP, ledTempOn ? HIGH : LOW);
  }

  // Máquina de estados
  switch (estado) {

    case LECTURA:
      if (timerLectura.update()) {                 // [pasó T]
        nivel = leerNivel();
        temperatura = sensorTemp.getTempCByIndex(0);
        sensorTemp.requestTemperatures();
        obtenerFecha(fechaLectura, sizeof(fechaLectura));
        estado = EVAL_NIVEL;
      }
      break;

    case EVAL_NIVEL:
      estado = (nivel <= nivelOp) ? NIVEL_NORMAL : DESAGUE;
      break;

    case NIVEL_NORMAL:                             // entry/ bomba OFF, led nivel OFF
      desaguando = false;
      digitalWrite(PIN_BOMBA, LOW);
      digitalWrite(PIN_LED_NIVEL, LOW);
      estado = EVAL_TEMP;
      break;

    case DESAGUE:                                  // entry/ bomba ON, ajustar parpadeo del led nivel
      desaguando = true;
      digitalWrite(PIN_BOMBA, HIGH);
      timerParpadeoNivel.setdelay(calcularIntervalo(nivel - nivelOp, MS_POR_CM));
      estado = EVAL_TEMP;
      break;

    case EVAL_TEMP:
      estado = (temperatura > tempMax) ? TEMP_ALTA : TEMP_NORMAL;
      break;

    case TEMP_NORMAL:                              // entry/ led temp OFF
      tempAlta = false;
      digitalWrite(PIN_LED_TEMP, LOW);
      estado = ENVIAR_PC;
      break;

    case TEMP_ALTA:                                // entry/ ajustar parpadeo
      tempAlta = true;
      timerParpadeoTemp.setdelay(calcularIntervalo(temperatura - tempMax, MS_POR_GRADO));
      estado = ENVIAR_PC;
      break;

    case ENVIAR_PC:
      // Formato: fecha,nivel,temperatura,estadoNivel,estadoTemp
      Serial.print(fechaLectura);    Serial.print(",");
      Serial.print(nivel, 1);        Serial.print(",");
      Serial.print(temperatura, 1);  Serial.print(",");
      Serial.print(desaguando ? "DESAGUE" : "NORMAL"); Serial.print(",");
      Serial.println(tempAlta ? "TEMP_ALTA" : "TEMP_OK");
      estado = LECTURA;
      break;
  }
}