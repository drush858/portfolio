-- V1 baseline schema for the portfolio tracker.
--
-- Corrected 2027-01-01 to match a mysqldump --no-data of the live
-- database, replacing the original entity-derived version. Column types,
-- defaults, indexes, and constraints below are the live ones, with two
-- deliberate exceptions:
--   * trade.trade_type is varchar(20) here; the live column is
--     enum('BUY','SELL'), which cannot store OPTION_EXPIRE trades.
--     V2 alters the live column to match.
--   * The live database also has a legacy `user` table (singular) that no
--     entity maps to. It is intentionally not recreated.
--
-- Existing databases are baselined at version 1 (baseline-on-migrate),
-- so this file only ever runs against a fresh, empty database.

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
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table account (
    is_active bit(1) default null,
    id binary(16) not null,
    user_id binary(16) not null,
    name varchar(255) not null,
    number varchar(255) not null,
    primary key (id),
    unique key uk_account_number_user (number, user_id),
    key fk_account_user (user_id),
    constraint fk_account_user foreign key (user_id) references users (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table holding (
    avg_cost double not null,
    quantity int not null,
    created_at datetime(6) default null,
    account_id binary(16) not null,
    id binary(16) not null,
    symbol varchar(255) not null,
    type varchar(20) not null default 'STOCK',
    expiration date default null,
    strike_price decimal(12, 2) default null,
    option_type varchar(10) default null,
    primary key (id),
    unique key uk_holding_account_symbol (account_id, symbol),
    key idx_holding_quantity (quantity),
    constraint fk_holding_account foreign key (account_id) references account (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table trade (
    price double not null,
    quantity int not null,
    trade_date datetime(6) not null,
    holding_id binary(16) not null,
    id binary(16) not null,
    symbol varchar(255) not null,
    trade_type varchar(20) not null,
    realized_pnl decimal(19, 4) default null,
    primary key (id),
    key idx_trade_holding_date (holding_id, trade_date, id),
    constraint fk_trade_holding foreign key (holding_id) references holding (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table cash_transaction (
    id binary(16) not null,
    account_id binary(16) not null,
    transaction_type varchar(20) not null,
    amount decimal(15, 2) not null,
    symbol varchar(16) default null,
    transaction_date datetime not null,
    description varchar(255) default null,
    created_at datetime not null default current_timestamp,
    source varchar(30) default null,
    editable tinyint(1) not null default 1,
    trade_id binary(16) default null,
    primary key (id),
    key idx_cash_tx_account_date (account_id, transaction_date),
    key idx_cash_tx_type (transaction_type),
    key idx_cash_tx_symbol (symbol),
    key fk_cash_transaction_trade (trade_id),
    constraint fk_cash_transaction_trade foreign key (trade_id) references trade (id),
    constraint fk_cash_tx_account foreign key (account_id) references account (id) on delete cascade
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table price_snapshot (
    id bigint not null auto_increment,
    symbol varchar(16) not null,
    price double not null,
    updated_at timestamp not null,
    primary key (id),
    unique key uk_price_snapshot_symbol (symbol)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
