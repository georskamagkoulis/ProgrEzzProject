-- A teacher may also sign in with Google. What is stored is not a secret: the number that
-- Google gives an account, which stays the same when its email changes and is never given to
-- another account. Null until the teacher first signs in this way.
alter table teacher add column google_sub varchar(255);
alter table teacher add constraint uq_teacher_google_sub unique (google_sub);
