SET REFERENTIAL_INTEGRITY FALSE;

DELETE FROM discussion_reply;
DELETE FROM discussion_topic;
DELETE FROM jupyter_lab_session;
DELETE FROM jupyter_sso_ticket;
DELETE FROM question_session_item;
DELETE FROM question_session;
DELETE FROM question_attempt;
DELETE FROM question_set_question;
DELETE FROM question_set;
DELETE FROM question_bank;
DELETE FROM question_detail;
DELETE FROM question_import_batch;
DELETE FROM game_attempt;
DELETE FROM game_session;
DELETE FROM game_version;
DELETE FROM game_definition;
DELETE FROM user_resource_progress;
DELETE FROM user_daily_learning;
DELETE FROM experience_log;
DELETE FROM learning_resource;
DELETE FROM course_chapter;
DELETE FROM course;
DELETE FROM tech_category;
DELETE FROM file_resource;

UPDATE sys_user
SET level = 1, experience = 0, level_name = '初学者', updated_at = CURRENT_TIMESTAMP
WHERE role = 'STUDENT';

ALTER TABLE discussion_reply ALTER COLUMN id RESTART WITH 1;
ALTER TABLE discussion_topic ALTER COLUMN id RESTART WITH 1;
ALTER TABLE jupyter_lab_session ALTER COLUMN id RESTART WITH 1;
ALTER TABLE jupyter_sso_ticket ALTER COLUMN id RESTART WITH 1;
ALTER TABLE question_session_item ALTER COLUMN id RESTART WITH 1;
ALTER TABLE question_attempt ALTER COLUMN id RESTART WITH 1;
ALTER TABLE question_set_question ALTER COLUMN id RESTART WITH 1;
ALTER TABLE question_set ALTER COLUMN id RESTART WITH 1;
ALTER TABLE question_bank ALTER COLUMN id RESTART WITH 1;
ALTER TABLE question_detail ALTER COLUMN id RESTART WITH 1;
ALTER TABLE game_attempt ALTER COLUMN id RESTART WITH 1;
ALTER TABLE game_version ALTER COLUMN id RESTART WITH 1;
ALTER TABLE game_definition ALTER COLUMN id RESTART WITH 1;
ALTER TABLE user_resource_progress ALTER COLUMN id RESTART WITH 1;
ALTER TABLE user_daily_learning ALTER COLUMN id RESTART WITH 1;
ALTER TABLE experience_log ALTER COLUMN id RESTART WITH 1;
ALTER TABLE learning_resource ALTER COLUMN id RESTART WITH 1;
ALTER TABLE course_chapter ALTER COLUMN id RESTART WITH 1;
ALTER TABLE course ALTER COLUMN id RESTART WITH 1;
ALTER TABLE tech_category ALTER COLUMN id RESTART WITH 1;
ALTER TABLE file_resource ALTER COLUMN id RESTART WITH 1;

SET REFERENTIAL_INTEGRITY TRUE;
