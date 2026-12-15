-- Starting list of regions in Athens, in Greek alphabetical order (accents ignored).
-- Region names only, never addresses (GDPR).
-- New regions are added with a new migration (V3, V4...), never by editing this file:
-- Flyway checksums every applied migration and refuses to start if one has changed.

insert into region (name) values
    ('Αγία Παρασκευή'),
    ('Άγιος Δημήτριος'),
    ('Αμπελόκηποι'),
    ('Βύρωνας'),
    ('Γαλάτσι'),
    ('Γλυφάδα'),
    ('Ζωγράφου'),
    ('Ηλιούπολη'),
    ('Καλλιθέα'),
    ('Κηφισιά'),
    ('Κυψέλη'),
    ('Λυκόβρυση'),
    ('Μαρούσι'),
    ('Μεταμόρφωση'),
    ('Νέα Ιωνία'),
    ('Νέα Σμύρνη'),
    ('Νέα Φιλαδέλφεια'),
    ('Νέο Ηράκλειο'),
    ('Παγκράτι'),
    ('Παλαιό Φάληρο'),
    ('Πατήσια'),
    ('Περιστέρι'),
    ('Πεύκη'),
    ('Χαλάνδρι'),
    ('Ψυχικό');
