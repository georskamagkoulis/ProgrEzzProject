-- Whether a student's email is really theirs. Nothing about their lessons is sent to an address
-- that nobody confirmed: a typing slip would send it to a stranger.

-- When the student confirmed the address they have now; null until then, and again after the
-- teacher changes the address.
alter table student add column email_confirmed_at timestamp with time zone;

-- Whether the personal link they have now was only emailed. Opening such a link shows that the
-- address is theirs; a link that the teacher handed over in another way does not.
alter table student add column answer_link_mailed boolean default false not null;

-- What an email is about: a newer one takes the place of those of its kind still waiting. No
-- default is needed: nothing has written emails yet.
alter table outgoing_email add column kind varchar(20) not null;
