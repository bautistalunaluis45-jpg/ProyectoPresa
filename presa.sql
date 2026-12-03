-- =====================================================
--  Proyecto Presa Inteligente - Sistemas Empotrados
--  Script de creación de la base de datos
-- =====================================================

-- Base de datos
CREATE DATABASE IF NOT EXISTS presa_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE presa_db;

-- Usuario que usarán los programas de Python y Java
CREATE USER IF NOT EXISTS 'presa'@'localhost' IDENTIFIED BY 'Presa_2026';
GRANT ALL PRIVILEGES ON presa_db.* TO 'presa'@'localhost';
FLUSH PRIVILEGES;

-- Tabla de lecturas enviadas por el ESP32
CREATE TABLE IF NOT EXISTS lecturas (
  id            INT AUTO_INCREMENT PRIMARY KEY,
  fecha         DATETIME      NOT NULL COMMENT 'Fecha y hora de la lectura (del ESP32)',
  nivel         DECIMAL(5,1)  NOT NULL COMMENT 'Nivel del agua en cm',
  temperatura   DECIMAL(5,1)  NOT NULL COMMENT 'Temperatura del agua en grados C',
  estado_nivel  ENUM('NORMAL','DESAGUE')   NOT NULL COMMENT 'Estado del control de nivel',
  estado_temp   ENUM('TEMP_OK','TEMP_ALTA') NOT NULL COMMENT 'Estado de la temperatura',
  INDEX idx_fecha (fecha)
) ENGINE=InnoDB;
