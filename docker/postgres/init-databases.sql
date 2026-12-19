-- Runs only on the first start of the postgres container (when the data volume is empty).
-- Creates one empty database per service; tables are created by Hibernate on service startup.
CREATE DATABASE memberdb;
CREATE DATABASE trainingdb;
CREATE DATABASE bookingdb;
CREATE DATABASE notificationdb;
