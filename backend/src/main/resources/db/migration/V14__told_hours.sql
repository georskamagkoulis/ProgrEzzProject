-- The weekly hours each student was last told by email, to find who must be told again after the
-- teacher uses another timetable. No row: never told any.
create table told_hours (
    -- Goes with the student (GDPR).
    student_id bigint        not null primary key references student (id) on delete cascade,
    -- Where they were sent: a student with a new address has not been told there. Emptied when
    -- the address changes, as the email may not have left yet.
    address    varchar(254)  not null,
    -- The lessons as WeeklyHours.summary() writes them; empty for "no lessons any more". Text and
    -- not foreign keys on purpose: deleting a subject must not make the student look informed.
    hours      varchar(2000) not null
);

-- 25 lessons with the longest names of subjects and regions need more than 4000.
alter table outgoing_email alter column body set data type varchar(8000);
