-- When a student could come for a lesson made up after a cancellation (stage 3d): the windows
-- the student chose among the teacher's MAKEUP hours, which the form shows apart from the
-- offered hours. Not ranked, and apart from time_preference on purpose: the engine places the
-- lessons of the normal timetable by time_preference only, so these hours never enter it.
create table student_makeup_window (
    student_id  bigint  not null references student (id) on delete cascade,
    day_of_week integer not null,
    start_time  time    not null,
    end_time    time    not null,
    constraint pk_student_makeup_window primary key (student_id, day_of_week, start_time),
    constraint ck_student_makeup_day check (day_of_week between 1 and 7),
    constraint ck_student_makeup_order check (end_time > start_time),
    constraint ck_student_makeup_start_step
            check (extract(minute from start_time) in (0, 15, 30, 45)
            and extract(second from start_time) = 0),
    constraint ck_student_makeup_end_step
            check (extract(minute from end_time) in (0, 15, 30, 45)
            and extract(second from end_time) = 0)
);
