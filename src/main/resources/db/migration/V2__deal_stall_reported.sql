-- Когда ядро последний раз сообщило о зависании сделки (DealStalled). Сбрасывается при движении по сделке.
alter table deal add column stall_reported_at timestamptz;
