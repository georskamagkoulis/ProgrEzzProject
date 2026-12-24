/**
 * The student form. One page for two links: /form#token, the teacher's, which adds a student,
 * and /answer#token, the student's own, which changes their answer.
 *
 * Everything from the server is shown as text, never as HTML.
 */
import {DAYS, GRADES, GROUPS, failureText, problemText} from "./texts.js";
import {ends, fromServer, join, overlaps, starts, toServer, toText} from "./hours.js";

const MAX_WINDOWS = 10;
const QUARTER = 15;

const token = location.hash.slice(1);
const changing = location.pathname === "/answer";

/**
 * What the student has chosen so far; the text fields keep their own values. Subjects stay in
 * the order chosen: the server names a wrong one by its position.
 */
const chosen = {subjects: new Map(), preferences: [], makeup: []};

/** What the server found wrong with a chosen window: it stays with it when the list changes. */
const faults = new Map();

const byId = (id) => document.getElementById(id);

/** Creates an element; the children may be texts or elements. */
function el(tag, properties, ...children) {
    const element = Object.assign(document.createElement(tag), properties);
    element.append(...children);
    return element;
}

// ---- Talking to the server

class Failure extends Error {
    constructor(status, {code, problems = []} = {}, retryAfter = 0) {
        super(`status ${status}`);
        this.problems = problems;
        this.text = failureText(status, code, retryAfter, changing);
    }
}

async function call(method, body, part = "") {
    const path = changing ? `/api/answer${part}` : `/api/form/${encodeURIComponent(token)}`;
    const headers = changing ? {"X-Answer-Token": token} : {};
    if (body) {
        headers["Content-Type"] = "application/json";
    }
    let response;
    try {
        response = await fetch(path, {method, headers, body: body && JSON.stringify(body)});
    } catch {
        throw new Failure(0);
    }
    if (!response.ok) {
        // Not every refusal has a body.
        throw new Failure(response.status, await response.json().catch(() => ({})),
            Number(response.headers.get("Retry-After")));
    }
    if (response.status === 204) {
        return {};
    }
    return response.json().catch(() => {
        // The connection broke inside the answer.
        throw new Failure(0);
    });
}

// ---- Subjects

function showSubjects(subjects) {
    byId("subjects").replaceChildren(...subjects.map((subject) => {
        const details = el("div", {className: "details"});
        const tick = el("input", {type: "checkbox", checked: chosen.subjects.has(subject.id)});
        const show = () => {
            details.hidden = !tick.checked;
            details.replaceChildren(...(tick.checked ? subjectDetails(subject) : []));
        };
        tick.onchange = () => {
            if (tick.checked) {
                chosen.subjects.set(subject.id, {lessonsPerWeek: 1, groupPreference: "EITHER"});
            } else {
                chosen.subjects.delete(subject.id);
            }
            show();
            showDaysHint();
        };
        show();
        const item = el("li", {}, el("label", {className: "check"}, tick,
            el("span", {}, subject.name)), details);
        item.dataset.subject = subject.id;
        return item;
    }));
}

/** How often, and alone or with others. */
function subjectDetails(subject) {
    const choice = chosen.subjects.get(subject.id);
    const times = el("select", {id: `times-${subject.id}`}, ...[1, 2, 3, 4, 5].map((n) =>
        el("option", {value: n}, n === 1 ? "1 φορά" : `${n} φορές`)));
    times.value = choice.lessonsPerWeek;
    times.onchange = () => {
        choice.lessonsPerWeek = Number(times.value);
        showDaysHint();
    };
    const groups = Object.entries(GROUPS).map(([value, text]) => {
        const option = el("input", {type: "radio", name: `group-${subject.id}`,
            checked: choice.groupPreference === value});
        option.onchange = () => {
            choice.groupPreference = value;
        };
        return el("label", {className: "check"}, option, el("span", {}, text));
    });
    return [el("label", {htmlFor: times.id}, "Πόσες φορές την εβδομάδα;"), times,
        el("fieldset", {}, el("legend", {}, "Ατομικό ή με άλλους μαθητές;"), ...groups)];
}

// ---- Hours

function whenText({day, start, end}) {
    return `${DAYS[day]} ${toText(start)} έως ${toText(end)}`;
}

function iconButton(icon, label, onclick) {
    const button = el("button", {type: "button", onclick}, icon);
    button.setAttribute("aria-label", label);
    return button;
}

/** Shows the hours chosen in a list: preferences in their order, or make-up hours. */
function showWindows(name) {
    const windows = chosen[name];
    const list = byId(name);
    const ranked = name === "preferences";
    list.replaceChildren(...windows.map((window, i) => {
        const buttons = el("div", {className: "buttons"});
        if (ranked && i > 0) {
            buttons.append(iconButton("↑", `Πιο πάνω: ${whenText(window)}`, () => {
                windows.splice(i - 1, 2, window, windows[i - 1]);
                showWindows(name);
                // The keyboard follows the window, never to ✕: a second Enter would delete it.
                list.children[i - 1].focus();
            }));
        }
        buttons.append(iconButton("✕", `Βγάλε: ${whenText(window)}`, () => {
            windows.splice(i, 1);
            showWindows(name);
            byId(`${name}-day`)?.focus();
        }));
        const when = el("div", {className: "when"}, el("strong", {}, DAYS[window.day]),
            el("span", {}, `${toText(window.start)} έως ${toText(window.end)}`));
        const rank = ranked ? [el("span", {className: "rank"}, `${i + 1}η`)] : [];
        const fault = faults.has(window) ? [problemElement(name, faults.get(window))] : [];
        return el("li", {tabIndex: -1}, ...rank, when, buttons, ...fault);
    }));
    list.hidden = windows.length === 0;
    showDaysHint();
}

/** Lessons of one subject are never on the same day: say so before the teacher has to. */
function showDaysHint() {
    const most = Math.max(0, ...[...chosen.subjects.values()].map((s) => s.lessonsPerWeek));
    const days = new Set(chosen.preferences.map((window) => window.day)).size;
    const hint = byId("days-hint");
    hint.hidden = days === 0 || days >= most;
    hint.textContent = `Ένα μάθημα που θέλεις ${most} φορές την εβδομάδα γίνεται σε ${most} `
        + "διαφορετικές μέρες. Βάλε ώρες και σε άλλη μέρα.";
}

function timeOptions(select, times) {
    select.replaceChildren(...times.map((time) => el("option", {value: time}, toText(time))));
}

/** The days with time for a lesson, in week order. */
function daysOf(offered, shortest) {
    return Object.keys(DAYS).filter((day) => starts(offered, day, shortest).length > 0);
}

/**
 * The day, start and end to add to a list, only from the hours offered. No day is chosen at
 * first: hours already filled in would look as if they counted.
 */
function showPicker(name, offered, shortest) {
    const picker = byId(`${name}-picker`);
    const day = el("select", {id: `${name}-day`}, el("option", {value: ""}, "Διάλεξε μέρα…"),
        ...daysOf(offered, shortest).map((value) => el("option", {value}, DAYS[value])));
    const start = el("select", {id: `${name}-start`});
    const end = el("select", {id: `${name}-end`});
    const error = el("p", {className: "error-text", id: `${name}-picker-error`, hidden: true});
    error.setAttribute("role", "alert");
    const labelled = (text, select) => el("div", {},
        el("label", {htmlFor: select.id}, text), select);
    const add = el("button", {type: "button"}, "Πρόσθεσε αυτή την ώρα");
    const rest = [labelled("Από", start), labelled("Έως", end), add];
    start.onchange = () => {
        timeOptions(end, ends(offered, day.value, Number(start.value), shortest));
        // All the time offered: nothing more to choose for those who can come at any hour.
        end.selectedIndex = end.length - 1;
        end.onchange();
    };
    end.onchange = () => {
        error.hidden = true;
    };
    day.onchange = () => {
        timeOptions(start, starts(offered, day.value, shortest));
        start.onchange();
        rest.forEach((part) => {
            part.hidden = day.value === "";
        });
    };
    day.onchange();
    add.onclick = () => {
        const window = {day: day.value, start: Number(start.value), end: Number(end.value)};
        error.textContent = reasonNotToAdd(name, window);
        error.hidden = error.textContent === "";
        if (error.hidden) {
            chosen[name].push(window);
            // Of the whole list, such as that it is empty; those of other windows stay.
            picker.parentElement.querySelector(":scope > [data-problem]")?.remove();
            showWindows(name);
            day.value = "";
            day.onchange();
            day.focus();
        }
    };
    picker.replaceChildren(labelled("Μέρα", day), ...rest, error);
}

/** Points out hours picked but not added, which would not be sent; whether there are any. */
function warnOfHoursNotAdded() {
    const forgotten = ["preferences", "makeup"].filter((name) => byId(`${name}-day`).value);
    forgotten.forEach((name) => {
        const error = byId(`${name}-picker-error`);
        error.textContent = "Αυτή η ώρα δεν έχει μπει ακόμα στη λίστα. Πάτα «Πρόσθεσε αυτή την "
            + "ώρα» ή, αν δεν τη θέλεις, γύρνα τη μέρα στο «Διάλεξε μέρα…».";
        error.hidden = false;
    });
    if (forgotten.length > 0) {
        byId(`${forgotten[0]}-day`).focus();
    }
    return forgotten.length > 0;
}

/** Empty if the window can be added. */
function reasonNotToAdd(name, window) {
    if (chosen[name].length === MAX_WINDOWS) {
        return problemText(name, "TOO_LONG");
    }
    const other = chosen[name].find((old) => overlaps(old, window));
    return other ? `Πέφτει πάνω στο «${whenText(other)}» που έχεις ήδη βάλει.` : "";
}

// ---- Problems the server found

function clearProblems() {
    faults.clear();
    byId("summary").hidden = true;
    document.querySelectorAll("[data-problem]").forEach((text) => text.remove());
    document.querySelectorAll("[aria-invalid]").forEach((input) => {
        input.removeAttribute("aria-invalid");
        input.setAttribute("aria-describedby", hintOf(input)?.id ?? "");
    });
}

function hintOf(input) {
    return input.closest(".field").querySelector(".hint");
}

function problemElement(field, text) {
    const element = el("p", {className: "error-text", id: `problem-${field}`}, text);
    element.dataset.problem = field;
    return element;
}

/** The place in the page of a field of the server, such as preferences[2].start. */
function placeOf(field) {
    const [, name, index] = /^(\w+)(?:\[(\d+)])?/.exec(field) ?? [];
    const whole = document.querySelector(`[data-field="${name}"]`);
    if (index === undefined) {
        return {name, place: whole};
    }
    if (chosen[name]?.[index]) {
        return {name, place: byId(name).children[index], window: chosen[name][index]};
    }
    const subject = [...chosen.subjects.keys()][index];
    return {name: `${name}[]`,
        place: document.querySelector(`[data-subject="${subject}"]`) ?? whole};
}

/** Shows each problem at its place, one at each; returns the places, from the top down. */
function showProblems(problems) {
    const places = new Set();
    for (const {field, code} of problems) {
        const {name, place, window} = placeOf(field);
        if (!place || places.has(place)) {
            continue;
        }
        places.add(place);
        const words = problemText(window ? `${name}[]` : name, code);
        const text = problemElement(field, words);
        if (window) {
            faults.set(window, words);
        }
        if (place.matches("section")) {
            place.querySelector("h2").after(text);
        } else {
            place.append(text);
        }
        const input = place.matches(".field") ? place.querySelector("input, select") : null;
        input?.setAttribute("aria-invalid", "true");
        input?.setAttribute("aria-describedby", `${hintOf(input)?.id ?? ""} ${text.id}`.trim());
    }
    return [...places].sort((a, b) =>
        (a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING ? -1 : 1));
}

function showFailure(failure) {
    const places = showProblems(failure.problems);
    const summary = byId("summary");
    summary.textContent = places.length > 0
        ? "Δεν στάλθηκε ακόμα. Διόρθωσε όσα είναι με κόκκινο και ξαναπάτα το κουμπί."
        : failure.text;
    summary.hidden = false;
    if (places.length > 0) {
        const item = places[0].matches(".windows > li");
        (item ? places[0] : places[0].querySelector("input, select")).focus({preventScroll: true});
        places[0].scrollIntoView({block: places[0].matches("section") ? "start" : "center"});
    } else {
        summary.focus();
    }
}

// ---- Sending

function answer() {
    return {
        student: {
            fullName: byId("fullName").value,
            email: byId("email").value,
            grade: byId("grade").value || null,
            regionId: Number(byId("regionId").value) || null,
            enrollments: [...chosen.subjects].map(([subjectId, choice]) =>
                ({subjectId, ...choice})),
            preferences: chosen.preferences.map(toServer),
            makeup: chosen.makeup.map(toServer),
        },
        confirmed: byId("confirmed").checked,
    };
}

async function send(event) {
    event.preventDefault();
    clearProblems();
    showWindows("preferences");
    showWindows("makeup");
    if (warnOfHoursNotAdded()) {
        return;
    }
    const submit = byId("send");
    const label = submit.textContent;
    // Nothing can change while it is sent: the answer names windows by their position.
    byId("form").inert = true;
    submit.disabled = true;
    submit.textContent = "Στέλνεται…";
    try {
        await call(changing ? "PUT" : "POST", answer());
        byId("form").hidden = true;
        byId("intro").hidden = true;
        if (changing) {
            showChanged();
        } else {
            showSent();
        }
        scrollTo(0, 0);
    } catch (failure) {
        if (!(failure instanceof Failure)) {
            throw failure;
        }
        byId("form").inert = false;
        showFailure(failure);
    } finally {
        submit.disabled = false;
        submit.textContent = label;
    }
}

function showChanged() {
    showMessage("Ο καθηγητής σου έχει πια αυτά που μόλις έστειλες. Αν έχεις ήδη ώρα για "
        + "μάθημα, ισχύει μέχρι να σου πει κάτι άλλο.");
    byId("title").textContent = "Αποθηκεύτηκε";
    byId("title").focus();
}

/** The same whether the email was new or not: only its owner may find out. */
function showSent() {
    byId("title").hidden = true;
    byId("sent-to").textContent = byId("email").value;
    byId("done").hidden = false;
    byId("done-title").focus();
}

// ---- Opening

function showMessage(text) {
    byId("message").textContent = text;
    byId("message").hidden = false;
}

function fillList(select, options) {
    select.replaceChildren(el("option", {value: ""}, "Διάλεξε…"),
        ...options.map(([value, text]) => el("option", {value}, text)));
}

function fillAnswer({student, confirmed}) {
    byId("fullName").value = student.fullName;
    byId("email").value = student.email;
    byId("grade").value = student.grade;
    byId("regionId").value = student.regionId;
    byId("email").disabled = true;
    byId("email-hint").textContent = "Αν άλλαξε, πες το στον καθηγητή σου.";
    byId("regionId").disabled = true;
    byId("region-hint").textContent = "Αν άλλαξες περιοχή, πες το στον καθηγητή σου.";
    student.enrollments.forEach(({subjectId, ...choice}) =>
        chosen.subjects.set(subjectId, choice));
    chosen.preferences = student.preferences.map(fromServer);
    chosen.makeup = student.makeup.map(fromServer);
    byId("confirm-field").hidden = confirmed;
    byId("title").textContent = "Άλλαξε τις ώρες σου";
    byId("send").textContent = "Αποθήκευσε την αλλαγή";
}

function showForm(form, hours) {
    const makeup = join(form.makeupHours.map(fromServer));
    const shortest = shortestOf(form);
    showSubjects(form.subjects);
    showWindows("preferences");
    showWindows("makeup");
    showPicker("preferences", hours, shortest);
    showPicker("makeup", makeup, shortest);
    byId("makeup-section").hidden = daysOf(makeup, shortest).length === 0
        && chosen.makeup.length === 0;
    byId("form").onsubmit = send;
    byId("form").hidden = false;
    byId("message").hidden = true;
}

/** Before the teacher sets lesson lengths, any quarter of an hour may do. */
function shortestOf(form) {
    return form.shortestLessonMinutes ?? QUARTER;
}

/**
 * Shows only the question whose the email is, and ends when the student has confirmed it.
 * Opening the link is not enough: mail programs open links too, to check them.
 */
function confirmEmail() {
    const button = byId("confirm-email-button");
    const error = byId("confirm-email-error");
    byId("title").hidden = true;
    byId("message").hidden = true;
    byId("confirm-email").hidden = false;
    byId("confirm-email-title").focus();
    return new Promise((confirmed, broken) => {
        button.onclick = async () => {
            button.disabled = true;
            error.hidden = true;
            try {
                await call("POST", undefined, "/email-confirmation");
                byId("confirm-email").hidden = true;
                byId("title").hidden = false;
                byId("intro").textContent = "Το email σου επιβεβαιώθηκε.";
                byId("intro").hidden = false;
                confirmed();
            } catch (failure) {
                if (!(failure instanceof Failure)) {
                    broken(failure);
                    return;
                }
                error.textContent = failure.text;
                error.hidden = false;
            } finally {
                button.disabled = false;
            }
        };
    });
}

async function open() {
    if (!token) {
        showMessage("Λείπει ένα κομμάτι από το link. Άνοιξέ το ολόκληρο, όπως σου το έστειλαν.");
        return;
    }
    try {
        let opened = await call("GET");
        const confirming = opened.emailToConfirm;
        const form = changing ? opened.form : opened;
        byId("teacher").textContent = `Ιδιαίτερα με: ${form.teacherName}`;
        byId("teacher").hidden = false;
        if (confirming) {
            await confirmEmail();
            // Only now does the server give the student's data.
            opened = await call("GET");
        }
        const hours = join(form.hours.map(fromServer));
        if (daysOf(hours, shortestOf(form)).length === 0 || form.subjects.length === 0) {
            showMessage("Η φόρμα δεν είναι έτοιμη ακόμα. Δοκίμασε ξανά αργότερα.");
            return;
        }
        fillList(byId("grade"), Object.entries(GRADES));
        fillList(byId("regionId"), form.regions.map(({id, name}) => [id, name]));
        if (changing) {
            fillAnswer(opened);
        } else {
            byId("intro").textContent = "Πες μας πότε μπορείς, για να βγει το πρόγραμμα της "
                + "χρονιάς.";
            byId("intro").hidden = false;
        }
        showForm(form, hours);
        if (confirming) {
            byId("intro").textContent = "Το email σου επιβεβαιώθηκε, δεν χρειάζεται τίποτα άλλο. "
                + "Αν θέλεις να αλλάξεις τις ώρες σου, κάν' το εδώ.";
            byId("title").focus();
        }
    } catch (failure) {
        if (!(failure instanceof Failure)) {
            throw failure;
        }
        showMessage(failure.text);
    }
}

// Another link opened in the same tab changes only the part after the #.
addEventListener("hashchange", () => location.reload());
open();
