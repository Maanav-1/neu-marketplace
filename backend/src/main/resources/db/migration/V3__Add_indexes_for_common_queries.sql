-- Browsing: active listings, by date or by price
CREATE INDEX idx_listings_status_created ON listings (status, created_at);
CREATE INDEX idx_listings_status_price ON listings (status, price);

-- A chat in order, and the newest message of each chat in the inbox
CREATE INDEX idx_messages_conversation_created ON messages (conversation_id, created_at);

-- The admins' queue of reports
CREATE INDEX idx_reports_status_created ON reports (status, created_at);
