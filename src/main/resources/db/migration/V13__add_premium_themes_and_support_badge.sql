-- Three more looks, for subscribers. The choice is kept after the end of a subscription: only what is shown changes.
alter table user_preferences
    drop constraint user_preferences_theme_check,
    add constraint user_preferences_theme_check check (theme in ('light', 'dark', 'citrus', 'retro', 'coral'));

-- The badge of those who support the project tells that they pay: they can hide it.
alter table users
    add column profile_show_support boolean not null default true;
