-- Both are optional. A rating goes from 0.5 to 5 stars, by half star.
alter table gigs
    add column rating numeric(2, 1) check (rating between 0.5 and 5 and mod(rating, 0.5) = 0),
    add column review text check (char_length(review) <= 2000);
