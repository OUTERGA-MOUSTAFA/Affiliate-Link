ALTER TABLE profile_profiles ADD COLUMN password VARCHAR(255);
*UPDATE profile_profiles SET password = '!' WHERE password IS NULL;

ALTER TABLE profile_profiles ALTER COLUMN password SET NOT NULL;