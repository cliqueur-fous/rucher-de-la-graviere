// include
#include "HX711.h"                  // bibliothèque pour piloter le capteur de poids
#include <Wire.h>                   // bibliothèque pour creer un bus I2C
#include <SoftwareSerial.h>         // bibliotheque pour creer un port serie

// special variable                          
HX711 scale;
SoftwareSerial hc06(2, 3); 
#define Addr 0x44         // SHT30 I2C address is 0x44(68)

//global variable
float Weight=0;
float Temperature=0;
float Humidity=0;
String Message="";  

void setup()
{
  
  Wire.begin(); // Initialise I2C communication as MASTER
  hc06.begin(9600); 
  scale.begin(4, 5);
  scale.tare(1000);
  scale.set_scale(20987.22);
  Serial.begin(9600);
  delay(300);
}

void loop()
{
  if(hc06.available())
  {
    Read_Bluetooth();
    Get_poids(Weight);
    Get_Temp_humi(Temperature, Humidity);
    Transmit_Bleutooth();
  }
}

void Read_Bluetooth()
{
  while (hc06.available() >0)
  {
    Message += (char)hc06.read(); 
    delay(10);
  }
  return 0;
}

void Transmit_Bleutooth()
{
  if (Message!="")
  {
    Serial.print(Message);
    Trame(Weight,Temperature,Humidity);
    hc06.print(Message);
    Message="";
  }  
}

void Get_poids(float &Value)
{
  if (scale.is_ready())
  {
    Value = scale.get_units(1000);  
  }
  return 0;
}

void Get_Temp_humi(float Value1, float &Value2)
{
unsigned int data[6];
  
  // Start I2C Transmission
  Wire.beginTransmission(Addr);
  // Send measurement command
  Wire.write(0x2C);
  Wire.write(0x06);
  // Stop I2C transmission
  Wire.endTransmission();
  delay(500);

  // Request 6 bytes of data
  Wire.requestFrom(Addr, 6);

  // Read 6 bytes of data
  // cTemp msb, cTemp lsb, cTemp crc, humidity msb, humidity lsb, humidity crc
  if (Wire.available() == 6)
  {
    data[0] = Wire.read();
    data[1] = Wire.read();
    data[2] = Wire.read();
    data[3] = Wire.read();
    data[4] = Wire.read();
    data[5] = Wire.read();
  }

  // Convert the data
  Value1 = ((((data[0] * 256.0) + data[1]) * 175) / 65535.0) - 45;
  Value2 = ((((data[3] * 256.0) + data[4]) * 100) / 65535.0);
  Serial.print(Value1,Value2);
  return 0;
}

void Trame(float &Value1, float &Value2, float &Value3 )
{
  Message= (String) Value1 + "/" + (String) Value2 + "/" + (String) Value3 + "/" + "\r\n";
  Value1 = 0;
  Value2 = 0;
  Value3 = 0;
  return 0;
}
