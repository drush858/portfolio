-- V1 baseline schema for the portfolio tracker.
--
-- Derived from the JPA entities in dr.portfolio.domain using Spring Boot's
-- default physical naming strategy (camelCase -> snake_case; no custom
-- naming strategy is configured) and Hibernate 7 / MySQL type mappings:
--   UUID          -> binary(16)
--   String        -> varchar(255) unless @Column(length = ...) says otherwise
--   enum (STRING) -> varchar(255) unless @Column(length = ...) says otherwise
--   BigDecimal    -> decimal(precision, scale); decimal(38, 2) when unspecified
--   LocalDateTime -> datetime(6)
--   Instant       -> datetime(6)
--   LocalDate     -> date
--   boolean/Boolean -> bit(1)
--   double        -> double
--   int           -> int
--
-- IMPORTANT: this file was derived from the entities, not dumped from the
-- live database. Before relying on it to recreate the database, dump the
-- real schema (mysqldump --no-data) and diff it against this file; see
-- README.md, "Verify the baseline against your real database". If they
-- differ, correct this file to match reality. That is safe even after
-- Flyway has baselined the existing database, because a baseline record
-- carries no checksum for V1 -- V1 only ever runs against a fresh, empty
-- database.
--
-- Foreign key constraint names here are readable names chosen for this
-- file; Hibernate's generated names (FK + hash) in the live database will
-- differ. That difference is harmless.

create table users (
    id binary(16) not null,
    username varchar(50) not null,
    email varchar(255) not null,
    password_hash varchar(255) not null,
    primary key (id),
    unique key uk_users_username (username),
    unique key uk_users_email (email),
    key idx_user_username (username),
    key idx_user_email (email)
) engine=InnoDB default charset=utf8mb4;

create table account (
    id binary(16) not null,
    name varchar(255) not null,
    number varchar(255) not null,
    is_active bit(1) default null,
    user_id binary(16) not null,
    primary key (id),
    unique key uk_account_number_user (number, user_id),
    constraint fk_account_user foreign key (user_id) references users (id)
) engine=InnoDB default charset=utf8mb4;

create table holding (
    id binary(16) not null,
    symbol varchar(255) not null,
    quantity int not null,
    avg_cost double not null,
    created_at datetime(6) default null,
    type varchar(255) not null,
    expiration date default null,
    strike_price decimal(38, 2) default null,
    option_type varchar(255) default null,
    account_id binary(16) not null,
    primary key (id),
    unique key uk_holding_account_symbol (account_id, symbol),
    constraint fk_holding_account foreign key (account_id) references account (id)
) engine=InnoDB default charset=utf8mb4;

create table trade (
    id binary(16) not null,
    symbol varchar(255) not null,
    quantity int not null,
    price double not null,
    trade_date datetime(6) not null,
    trade_type varchar(255) not null,
    realized_pnl decimal(19, 4) default null,
    holding_id binary(16) not null,
    primary key (id),
    key idx_trade_holding_date (holding_id, trade_date, id),
    constraint fk_trade_holding foreign key (holding_id) references holding (id)
) engine=InnoDB default charset=utf8mb4;

create table cash_transaction (
    id binary(16) not null,
    transaction_type varchar(20) not null,
    amount decimal(19, 4) not null,
    symbol varchar(16) default null,
    transaction_date datetime(6) not null,
    description varchar(255) default null,
    source varchar(30) default null,
    editable bit(1) not null,
    account_id binary(16) not null,
    trade_id binary(16) default null,
    primary key (id),
    key idx_cash_account (account_id),
    key idx_cash_date (transaction_date),
    key idx_cash_symbol (symbol),
    constraint fk_cash_transaction_account foreign key (account_id) references account (id),
    constraint fk_cash_transaction_trade foreign key (trade_id) references trade (id)
) engine=InnoDB default charset=utf8mb4;

-- PriceSnapshot declares the symbol unique twice (table constraint and
-- column unique = true); one unique key here is functionally identical.
create table price_snapshot (
    id bigint not null auto_increment,
    symbol varchar(255) not null,
    price double not null,
    updated_at datetime(6) not null,
    primary key (id),
    unique key uk_price_snapshot_symbol (symbol)
) engine=InnoDB default charset=utf8mb4;
