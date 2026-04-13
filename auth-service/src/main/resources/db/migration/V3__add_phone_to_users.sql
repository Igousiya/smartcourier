-- V3__add_phone_to_users.sql

ALTER TABLE users ADD COLUMN phone TEXT UNIQUE;
