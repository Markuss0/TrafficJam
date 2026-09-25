ALTER TABLE profiles
    ADD COLUMN profile_image bytea,
    ADD COLUMN profile_image_mime_type varchar(32),
    ADD CONSTRAINT profiles_profile_image_consistent CHECK (
        (profile_image IS NULL AND profile_image_mime_type IS NULL)
        OR
        (profile_image IS NOT NULL AND profile_image_mime_type IN ('image/jpeg', 'image/png', 'image/webp'))
    ),
    ADD CONSTRAINT profiles_profile_image_size CHECK (
        profile_image IS NULL OR octet_length(profile_image) <= 2097152
    );
