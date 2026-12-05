-- Admin hérite de Profile (JOINED) : même id que la ligne de profile_profiles
CREATE TABLE profile_admins (
    id BIGINT PRIMARY KEY REFERENCES profile_profiles(id) ON DELETE CASCADE
);