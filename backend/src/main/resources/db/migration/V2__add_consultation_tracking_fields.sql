ALTER TABLE appointment
ADD COLUMN check_in_time TIMESTAMP NULL,
ADD COLUMN consultation_start_time TIMESTAMP NULL,
ADD COLUMN consultation_end_time TIMESTAMP NULL,
ADD COLUMN actual_consultation_duration INTEGER NULL;