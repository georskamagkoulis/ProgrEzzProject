-- How many lessons a timetable had, and how many students each lesson had, when it was built.
-- Erasing a student or deleting a subject cascades into saved timetables; fewer rows than
-- these counts tell the teacher that the timetable needs building again.
-- The backfill counts the rows there today: a timetable that already lost rows before V5
-- is not flagged (none existed in production when V5 was written).
alter table timetable add column lesson_count integer;
alter table timetable_lesson add column seat_count integer;

update timetable_lesson set seat_count = (select count(*) from timetable_seat s
        where s.timetable_lesson_id = timetable_lesson.id);
update timetable set lesson_count = (select count(*) from timetable_lesson l
        where l.timetable_id = timetable.id);

alter table timetable alter column lesson_count set not null;
alter table timetable_lesson alter column seat_count set not null;
alter table timetable add constraint ck_timetable_lesson_count check (lesson_count >= 0);
alter table timetable_lesson add constraint ck_timetable_lesson_seat_count
        check (seat_count >= 1);
