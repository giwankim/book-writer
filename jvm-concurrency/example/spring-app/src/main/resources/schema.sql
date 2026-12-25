drop table if exists booking;
drop table if exists hotel;
create table hotel (
    id varchar(20) primary key,
    name varchar(100) not null,
    city varchar(100) not null,
    rooms_left int not null
);
create table booking (
    id bigint generated always as identity primary key,
    hotel_id varchar(20) not null,
    guest varchar(50) not null,
    price_cents int not null
);
