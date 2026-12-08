DROP TABLE IF EXISTS app_schema.payments;
DROP TABLE IF EXISTS app_schema.coaches_training_programs;
DROP TABLE IF EXISTS app_schema.training_programs;

DELETE FROM app_schema.tour_records WHERE route = '/training-programs';
DELETE FROM app_schema.tours WHERE route = '/training-programs';
