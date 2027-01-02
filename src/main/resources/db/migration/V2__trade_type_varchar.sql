-- The live trade.trade_type column is enum('BUY','SELL'), which cannot
-- store OPTION_EXPIRE trades (TradeType has three values). Widen it to
-- varchar(20) to match the entity. On a fresh database V1 already
-- creates it as varchar(20), so this is a no-op there.
alter table trade modify trade_type varchar(20) not null;
