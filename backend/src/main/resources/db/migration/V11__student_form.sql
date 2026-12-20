-- The form students fill in, and the personal link each gets to change their answer.

-- One link per teacher. Stored as it is, not as a hash: the teacher sends it to all students
-- and must be able to see it again. It opens only an empty form, never anyone's data.
create table student_form (
    teacher_id bigint      not null primary key references teacher (id) on delete cascade,
    token      varchar(64) not null,
    -- A closed form keeps its link, so that it can open again.
    is_open    boolean     not null,
    constraint uq_student_form_token unique (token)
);

-- SHA-256 of the personal link, which does open a student's data; null for a student whom the
-- teacher added, until the teacher asks for a link.
alter table student add column answer_token_hash varchar(64);
alter table student add constraint uq_student_answer_token unique (answer_token_hash);

-- When the student confirmed being 15 or older, or that a parent knows; null if the teacher
-- added the student.
alter table student add column confirmed_at timestamp with time zone;

-- Counts the changes students make to their answers. A timetable keeps the count it was built
-- with and a student the count of their last change, so the teacher sees who changed something
-- the timetable does not know. A count, not a time: a change saved while the build reads its
-- data has an earlier time than the build, which still did not see it.
alter table teacher add column answers_version integer default 0 not null;
alter table timetable add column answers_version integer default 0 not null;
alter table student add column answer_version integer default 0 not null;
alter table teacher add constraint ck_teacher_answers_version check (answers_version >= 0);
alter table timetable add constraint ck_timetable_answers_version
        check (answers_version >= 0);
alter table student add constraint ck_student_answer_version check (answer_version >= 0);
