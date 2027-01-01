-- A code belongs to the request that asked for it, not to the teacher's email: whoever knows
-- only the email can no longer use up the tries of the teacher's code, nor replace it.

-- They last ten minutes and have no request; whoever waits for one asks again.
delete from login_code;

-- SHA-256 in hexadecimal of the secret that only the device that asked was given.
alter table login_code add column request_hash varchar(64) not null;
alter table login_code add constraint uq_login_code_request unique (request_hash);
