-- How a single week differs from the timetable, as each student was last told by email. No row:
-- told nothing about that week.
create table told_week (
    student_id bigint        not null references student (id) on delete cascade,
    -- The Monday of the week.
    week_start date          not null,
    -- Emptied when the student's address changes, as in told_hours.
    address    varchar(254)  not null,
    -- As StudentWeek.summary() writes it; empty for "as usual again". Not foreign keys, as in
    -- told_hours: another timetable deletes the changes, and the student must hear of it.
    changes    varchar(4000) not null,
    -- The last moment, in the teacher's time, of anything the student was ever told of this week:
    -- until then they may still go to, or miss, a lesson because of it.
    matters_until timestamp  not null,
    constraint pk_told_week primary key (student_id, week_start)
);

-- Which week an email is about, as yyyy-mm-dd; empty if none. A newer email replaces a waiting one
-- of its kind only for the same week.
alter table outgoing_email add column about_week varchar(10) default '' not null;
