import { Directory, File, Paths } from "expo-file-system";
import { printToFileAsync } from "expo-print";
import { shareAsync } from "expo-sharing";
import { Platform } from "react-native";

import { PAGE } from "./timetableHtml";

const EXPORTS = "exports";
/** Every place in the app's cache that may hold names: ours, and where expo-print writes. */
const PLACES = [EXPORTS, "Print"];

const PDF = { ending: "pdf", mimeType: "application/pdf", UTI: "com.adobe.pdf" };
const EXCEL = {
    ending: "xlsx",
    mimeType: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    UTI: "org.openxmlformats.spreadsheetml.sheet",
};

/**
 * Deletes the copies of the files made so far: they hold names of students. Never fails: what
 * could not be deleted now is tried again next time.
 */
export function clearExports(): void {
    for (const place of PLACES) {
        try {
            const directory = new Directory(Paths.cache, place);
            if (directory.exists) {
                directory.delete();
            }
        } catch {
            // Not worth stopping the app for; the next call tries again.
        }
    }
}

/**
 * Makes a file and opens the phone's own window to save, print or send it. Nothing opens if it
 * is no longer wanted once the file is ready. No copy stays, but on Android after sharing: the
 * other app may still be reading it, so it goes with the next file, the next start of the app,
 * or the sign-out.
 */
async function share(name: string, { ending, mimeType, UTI }: typeof PDF,
    fill: (file: File) => Promise<void>, wanted: () => boolean): Promise<void> {
    clearExports();
    const directory = new Directory(Paths.cache, EXPORTS);
    directory.create({ intermediates: true, idempotent: true });
    const file = new File(directory, `${name}.${ending}`);
    let stillRead = false;
    try {
        await fill(file);
        if (wanted()) {
            await shareAsync(file.uri, { mimeType, UTI, dialogTitle: "Το πρόγραμμα" });
            stillRead = Platform.OS === "android";
        }
    } finally {
        if (!stillRead) {
            clearExports();
        }
    }
}

/** Shares a PDF of one page sideways, made out of HTML; name is without ".pdf". */
export function sharePdf(name: string, html: string, wanted: () => boolean): Promise<void> {
    return share(name, PDF, async (file) => {
        const printed = await printToFileAsync({ html, ...PAGE,
            // Android would enlarge the letters as the phone does, and the week not fit on a page.
            textZoom: 100,
            margins: { top: 0, right: 0, bottom: 0, left: 0 } });
        await new File(printed.uri).move(file, { overwrite: true });
    }, wanted);
}

/** Shares an Excel file that the server made; name is without ".xlsx". */
export function shareExcel(name: string, content: Uint8Array,
    wanted: () => boolean): Promise<void> {
    return share(name, EXCEL, (file) => file.write(content), wanted);
}
