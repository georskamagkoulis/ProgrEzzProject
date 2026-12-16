-- The best timetable of the build an alternative belongs to; null for a best timetable.
-- Lets the server, not the app, know which timetables the teacher was shown. Set to null when
-- that best timetable is deleted (a new build), so an active alternative outlives its build.
alter table timetable add column alternative_of bigint references timetable (id)
        on delete set null;
create index ix_timetable_alternative_of on timetable (alternative_of);
