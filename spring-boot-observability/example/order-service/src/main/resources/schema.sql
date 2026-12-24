create table if not exists orders (
    id             varchar(36) primary key,
    customer_id    varchar(64)  not null,
    item           varchar(100) not null,
    quantity       int          not null,
    payment_method varchar(16)  not null,
    status         varchar(16)  not null
);
