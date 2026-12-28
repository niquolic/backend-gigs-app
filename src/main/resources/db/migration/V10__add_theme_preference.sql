-- Look of the website, chosen in the account. Light for everyone until they choose.
alter table user_preferences
    add column theme text not null default 'light' check (theme in ('light', 'dark'));
