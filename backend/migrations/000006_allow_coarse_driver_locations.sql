ALTER TABLE current_driver_locations
    DROP CONSTRAINT current_driver_locations_accuracy_meters_check;

ALTER TABLE current_driver_locations
    ADD CONSTRAINT current_driver_locations_accuracy_meters_check
        CHECK (accuracy_meters >= 0 AND accuracy_meters <= 100);
