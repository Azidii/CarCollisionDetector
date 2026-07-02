#include <Wire.h>
#include <Adafruit_Sensor.h>
#include <Adafruit_ADXL345_U.h>
#include <LiquidCrystal_I2C.h>
#include <TinyGPS++.h>
#include <WiFi.h>
#include <HTTPClient.h>
#include <time.h>

// --- WiFi credentials ---
#define WIFI_SSID     ""
#define WIFI_PASSWORD ""

// --- Firebase ---
#define FIREBASE_URL  ""

// --- Pin Definitions ---
#define LED_BUILTIN    2
#define SOUND_ANALOG  34
#define SOUND_DIGITAL 35
#define TRIG_PIN       5
#define ECHO_PIN      18
#define BUZZER_PIN    19

// --- GPS (hardware UART2) ---
#define GPS_RX_PIN     4
#define GPS_TX_PIN    17
#define GPS_BAUD    9600

// --- I2C ---
#define I2C_SDA       21
#define I2C_SCL       22

TinyGPSPlus gps;
LiquidCrystal_I2C lcd(0x27, 16, 2);
Adafruit_ADXL345_Unified accel = Adafruit_ADXL345_Unified(12345);

#define MILD_THRESHOLD     13.0
#define MODERATE_THRESHOLD 20.0
#define SEVERE_THRESHOLD   35.0

#define DIST_SAFE      50
#define DIST_WARNING   30
#define DIST_DANGER    15
#define DIST_CRITICAL   5

#define VOL_WARNING   20
#define VOL_DANGER    60
#define VOL_CRITICAL 128

#define COLLISION_DISPLAY_TIME 6000

unsigned long lastBlink = 0;
unsigned long lastBuzz = 0;
unsigned long lastSensorUpdate = 0;
unsigned long lastGPSPrint = 0;
bool ledState = false;
bool buzzState = false;
unsigned long collisionTime = 0;
bool collisionActive = false;
bool lcdFound = false;
bool accelFound = false;
int buzzInterval = 1000;
float currentDistance = 999;

double lastLat = 0;
double lastLng = 0;
bool gpsHasFix = false;
unsigned long gpsCharsProcessed = 0;

void buzzerWrite(int volume) {
  ledcWrite(BUZZER_PIN, volume);
}

void syncTime() {
  if (WiFi.status() != WL_CONNECTED) {
    Serial.println("No WiFi, skipping time sync.");
    return;
  }

  // Philippines is UTC+8
  configTime(8 * 3600, 0, "pool.ntp.org", "time.nist.gov", "time.google.com");

  Serial.print("Syncing time with NTP");
  struct tm timeinfo;
  int attempts = 0;

  while (attempts < 30) {
    if (getLocalTime(&timeinfo)) {
      if (timeinfo.tm_year > 100) { // year > 2000 means valid
        Serial.println(" Done!");
        Serial.print("Current time: ");
        Serial.println(&timeinfo, "%Y-%m-%d %H:%M:%S");
        return;
      }
    }
    delay(500);
    Serial.print(".");
    attempts++;
  }
  Serial.println(" Failed! Time may be wrong.");
}

void connectWiFi() {
  Serial.print("Connecting to WiFi: ");
  Serial.println(WIFI_SSID);

  if (lcdFound) {
    lcd.setCursor(0, 0);
    lcd.print("Connecting WiFi ");
    lcd.setCursor(0, 1);
    lcd.print(WIFI_SSID);
  }

  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
  int attempts = 0;
  while (WiFi.status() != WL_CONNECTED && attempts < 20) {
    delay(500);
    Serial.print(".");
    attempts++;
  }

  if (WiFi.status() == WL_CONNECTED) {
    Serial.println("\nWiFi connected!");
    Serial.print("IP: ");
    Serial.println(WiFi.localIP());
    if (lcdFound) {
      lcd.setCursor(0, 0);
      lcd.print("WiFi Connected! ");
      lcd.setCursor(0, 1);
      lcd.print(WiFi.localIP());
      delay(2000);
    }
  } else {
    Serial.println("\nWiFi failed! Continuing without it.");
    if (lcdFound) {
      lcd.setCursor(0, 0);
      lcd.print("WiFi Failed!    ");
      lcd.setCursor(0, 1);
      lcd.print("No internet     ");
      delay(2000);
    }
  }
}

void sendToFirebase(String severity, double lat, double lng, bool hasFix) {
  if (WiFi.status() != WL_CONNECTED) {
    Serial.println("WiFi not connected, skipping Firebase update.");
    return;
  }

  // Get properly synced time
  struct tm timeinfo;
  String timestamp = "Unknown";
  if (getLocalTime(&timeinfo) && timeinfo.tm_year > 100) {
    char timeStr[30];
    strftime(timeStr, sizeof(timeStr), "%Y-%m-%d %H:%M:%S", &timeinfo);
    timestamp = String(timeStr);
  }

  HTTPClient http;

  String json = "{";
  json += "\"severity\":\"" + severity + "\",";
  json += "\"latitude\":" + String(lat, 6) + ",";
  json += "\"longitude\":" + String(lng, 6) + ",";
  json += "\"timestamp\":\"" + timestamp + "\",";
  json += "\"gpsFixed\":" + String(hasFix ? "true" : "false");
  json += "}";

  Serial.print("Sending to Firebase: ");
  Serial.println(json);

  // Send to latest node
  String latestUrl = String(FIREBASE_URL) + "/collisions/latest.json";
  http.begin(latestUrl);
  http.addHeader("Content-Type", "application/json");
  int responseCode = http.PUT(json);
  Serial.print("Firebase latest update: ");
  Serial.println(responseCode);
  http.end();

  // Send to history node
  String historyUrl = String(FIREBASE_URL) + "/collisions/history.json";
  http.begin(historyUrl);
  http.addHeader("Content-Type", "application/json");
  responseCode = http.POST(json);
  Serial.print("Firebase history update: ");
  Serial.println(responseCode);
  http.end();
}

float getDistance() {
  digitalWrite(TRIG_PIN, LOW);
  delayMicroseconds(2);
  digitalWrite(TRIG_PIN, HIGH);
  delayMicroseconds(10);
  digitalWrite(TRIG_PIN, LOW);
  long duration = pulseIn(ECHO_PIN, HIGH, 10000);
  if (duration == 0) return 999;
  return duration * 0.034 / 2;
}

void initLCD() {
  Wire.beginTransmission(0x27);
  if (Wire.endTransmission() == 0) {
    lcdFound = true;
    Serial.println("LCD found at 0x27");
  } else {
    Wire.beginTransmission(0x3F);
    if (Wire.endTransmission() == 0) {
      lcd = LiquidCrystal_I2C(0x3F, 16, 2);
      lcdFound = true;
      Serial.println("LCD found at 0x3F");
    } else {
      Serial.println("No LCD found!");
    }
  }

  if (lcdFound) {
    lcd.begin(16, 2);
    lcd.backlight();
    lcd.setCursor(0, 0);
    lcd.print("Car Collision   ");
    lcd.setCursor(0, 1);
    lcd.print("Detector Ready  ");
    delay(2000);
  }
}

void scanI2C() {
  byte count = 0;
  Serial.println("Scanning I2C bus...");
  for (byte addr = 1; addr < 127; addr++) {
    Wire.beginTransmission(addr);
    if (Wire.endTransmission() == 0) {
      Serial.print("Found device at 0x");
      if (addr < 16) Serial.print("0");
      Serial.println(addr, HEX);
      count++;
    }
  }
  if (count == 0) Serial.println("No I2C devices found.");
}

void collisionAlarm() {
  for (int i = 0; i < 3; i++) {
    buzzerWrite(VOL_CRITICAL);
    delay(500);
    buzzerWrite(0);
    delay(200);
  }
}

void updateGPS() {
  while (Serial2.available() > 0) {
    char c = Serial2.read();
    gps.encode(c);
    gpsCharsProcessed++;
  }
  if (gps.location.isValid()) {
    lastLat = gps.location.lat();
    lastLng = gps.location.lng();
    gpsHasFix = true;
  }
}

void setup() {
  Serial.begin(115200);
  delay(1000);

  Wire.begin(I2C_SDA, I2C_SCL);
  Serial2.begin(GPS_BAUD, SERIAL_8N1, GPS_RX_PIN, GPS_TX_PIN);

  ledcAttach(BUZZER_PIN, 2000, 8);
  buzzerWrite(0);

  pinMode(LED_BUILTIN, OUTPUT);
  pinMode(SOUND_DIGITAL, INPUT);
  pinMode(TRIG_PIN, OUTPUT);
  pinMode(ECHO_PIN, INPUT);

  scanI2C();
  initLCD();
  connectWiFi();
  syncTime();

  accelFound = accel.begin();
  if (!accelFound) {
    Serial.println("No ADXL345 detected! Check wiring.");
  } else {
    accel.setRange(ADXL345_RANGE_16_G);
    Serial.println("ADXL345 found and configured.");
  }

  Serial.println("=================================");
  Serial.println("System ready (ESP32)");
  Serial.println("GPS on hardware UART2 (GPIO4 RX)");
  Serial.println("Waiting for GPS fix...");
  Serial.println("=================================");
}

void loop() {
  updateGPS();

  float magnitude = 0;
  String severity = "";

  if (accelFound) {
    sensors_event_t event;
    accel.getEvent(&event);
    float x = event.acceleration.x;
    float y = event.acceleration.y;
    float z = event.acceleration.z;
    magnitude = sqrt(x*x + y*y + z*z);

    if (magnitude > SEVERE_THRESHOLD)        severity = "SEVERE";
    else if (magnitude > MODERATE_THRESHOLD) severity = "MODERATE";
    else if (magnitude > MILD_THRESHOLD)     severity = "MILD";
  }

  if (severity != "") {
    collisionActive = true;

    Serial.print("*** COLLISION: ");
    Serial.print(severity);
    Serial.print(" | Mag: ");
    Serial.print(magnitude);
    Serial.print(" | Lat: ");
    Serial.print(gpsHasFix ? String(lastLat, 6) : "N/A");
    Serial.print(" | Lng: ");
    Serial.println(gpsHasFix ? String(lastLng, 6) : "N/A");

    sendToFirebase(severity, lastLat, lastLng, gpsHasFix);

    if (lcdFound) {
      lcd.setCursor(0, 0);
      lcd.print("!! COLLISION !! ");
      lcd.setCursor(0, 1);
      if (gpsHasFix) {
        String coordDisplay = String(lastLat, 4) + "," + String(lastLng, 4);
        lcd.print(coordDisplay.substring(0, 16));
      } else {
        lcd.print("No GPS Fix!     ");
      }
    }

    collisionAlarm();
    collisionTime = millis();
  }

  if (collisionActive && millis() - collisionTime > COLLISION_DISPLAY_TIME) {
    collisionActive = false;
    buzzerWrite(0);
  }

  if (!collisionActive && millis() - lastSensorUpdate >= 100) {
    lastSensorUpdate = millis();
    currentDistance = getDistance();

    if (lcdFound) {
      // Line 1 - distance status
      lcd.setCursor(0, 0);
      if (currentDistance <= DIST_CRITICAL)      lcd.print("!! STOP NOW !!  ");
      else if (currentDistance <= DIST_DANGER)   lcd.print("** DANGER **    ");
      else if (currentDistance <= DIST_WARNING)  lcd.print("* WARNING *     ");
      else if (currentDistance <= DIST_SAFE)     lcd.print("Caution         ");
      else                                       lcd.print("Status: OK      ");

      // Line 2 - GPS status
      lcd.setCursor(0, 1);
      if (gpsHasFix) {
        lcd.print("GPS: Ready      ");
      } else {
        lcd.print("GPS: Acquiring  ");
      }
    }
  }

  if (millis() - lastBlink >= 500) {
    ledState = !ledState;
    digitalWrite(LED_BUILTIN, ledState ? LOW : HIGH);
    lastBlink = millis();
  }

  if (!collisionActive) {
    if (currentDistance <= DIST_CRITICAL) {
      buzzerWrite(VOL_CRITICAL);
    } else if (currentDistance <= DIST_DANGER) {
      buzzInterval = 150;
      if (millis() - lastBuzz >= buzzInterval) {
        buzzState = !buzzState;
        buzzerWrite(buzzState ? VOL_DANGER : 0);
        lastBuzz = millis();
      }
    } else if (currentDistance <= DIST_WARNING) {
      buzzInterval = 400;
      if (millis() - lastBuzz >= buzzInterval) {
        buzzState = !buzzState;
        buzzerWrite(buzzState ? VOL_WARNING : 0);
        lastBuzz = millis();
      }
    } else if (currentDistance <= DIST_SAFE) {
      buzzInterval = 800;
      if (millis() - lastBuzz >= buzzInterval) {
        buzzState = !buzzState;
        buzzerWrite(buzzState ? VOL_WARNING : 0);
        lastBuzz = millis();
      }
    } else {
      buzzerWrite(0);
    }
  }

  if (millis() - lastGPSPrint >= 5000) {
    lastGPSPrint = millis();
    Serial.print("GPS Satellites: ");
    Serial.print(gps.satellites.isValid() ? gps.satellites.value() : 0);
    Serial.print(" | Fix: ");
    Serial.print(gpsHasFix ? "YES" : "NO (acquiring...)");
    Serial.print(" | Chars processed: ");
    Serial.print(gpsCharsProcessed);
    Serial.print(" | WiFi: ");
    Serial.println(WiFi.status() == WL_CONNECTED ? "Connected" : "Disconnected");
    if (!accelFound) {
      Serial.println("(ADXL345 not detected — collision detection disabled)");
    }
  }
}