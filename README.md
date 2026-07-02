# CarCollisionDetector
**Module Used: ESP32 with Expansion Board**

**LCD (I2C 16x2)**

VCC → 5V
GND → GND
SDA → D21 S
SCL → D22 S

**ADXL345 Accelerometer (I2C)**

VCC → 3V3
GND → GND
SDA → D21 (same row as LCD) S
SCL → D22 (same row as LCD) S

**HC-SR04 Ultrasonic**

VCC → 5V
GND → GND
TRIG → D5 S
ECHO → D18 S

**Buzzer**

+ → D19 S
- → GND

**Sound Sensor 1 (analog)**

VCC → 3V3
GND → GND
AO → D34 S

**Sound Sensor 2 (digital)**

VCC → 3V3
GND → GND
DO → D35 S

**GPS NEO-6M**

VCC → 5V
GND → GND
TX → D4 S
RX → leave unconnected
