-- The region of the tutoring school whose hours are the teacher's BLOCKED windows, so that the
-- engine can route the teacher to and from it. Only the region, never an address. Empty for a
-- teacher without blocked hours.
alter table teacher add column school_region_id bigint references region (id);
