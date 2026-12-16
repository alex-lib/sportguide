ALTER TABLE app_schema.subscribers
    ALTER COLUMN get_events SET DEFAULT TRUE,
    ALTER COLUMN get_weather SET DEFAULT TRUE,
    ALTER COLUMN get_places SET DEFAULT TRUE,
    ALTER COLUMN get_coaches SET DEFAULT TRUE,
    ALTER COLUMN get_joint_trainings SET DEFAULT TRUE;
