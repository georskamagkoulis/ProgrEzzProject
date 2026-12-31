import { Alert, Platform } from "react-native";
import { act, fireEvent, screen } from "@testing-library/react-native";
import { printToFileAsync } from "expo-print";
import { shareAsync } from "expo-sharing";

import { ExportButton } from "../src/ui/ExportButton";
import { answer, serverRoutes } from "../testing/fakeFetch";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-print", () => ({ printToFileAsync: jest.fn() }));
jest.mock("expo-sharing", () => ({ shareAsync: jest.fn() }));

/** The files on the phone, by address. */
const mockFiles = new Map<string, unknown>();
let mockMoveFails = false;

jest.mock("expo-file-system", () => {
    class Directory {
        uri: string;
        constructor(parent: string, name: string) {
            this.uri = `${parent}/${name}`;
        }
        get exists() {
            return [...mockFiles.keys()].some((uri) => uri.startsWith(this.uri));
        }
        create() {}
        delete() {
            [...mockFiles.keys()].filter((uri) => uri.startsWith(this.uri))
                .forEach((uri) => mockFiles.delete(uri));
        }
    }
    class File {
        uri: string;
        constructor(parent: Directory | string, name?: string) {
            this.uri = typeof parent === "string" ? parent : `${parent.uri}/${name}`;
        }
        async write(content: unknown) {
            mockFiles.set(this.uri, content);
        }
        async move(to: File) {
            if (mockMoveFails) {
                throw new Error("No space");
            }
            mockFiles.set(to.uri, mockFiles.get(this.uri));
            mockFiles.delete(this.uri);
        }
    }
    return { Directory, File, Paths: { cache: "file:///cache" } };
});

const EXCEL_PATH = "/api/timetables/active/excel";
const CONTENT = new Uint8Array([80, 75, 3, 4]);

const excelAnswer = () => ({ ...answer(200), arrayBuffer: async () => CONTENT.buffer });

/** Presses the button, and one of the answers of its dialog. */
async function choose(kind: string) {
    await fireEvent.press(await screen.findByText("Κατέβασε ή στείλε το πρόγραμμα"));
    const buttons = jest.mocked(Alert.alert).mock.calls.at(-1)?.[2] ?? [];
    await act(async () => {
        buttons.find((button) => button.text === kind)?.onPress?.();
    });
}

/** The files that are on the phone at the moment that the window to share opens. */
function filesWhenShared(): Map<string, unknown> {
    const seen = new Map<string, unknown>();
    jest.mocked(shareAsync).mockImplementation(async () => {
        mockFiles.forEach((content, uri) => seen.set(uri, content));
    });
    return seen;
}

async function showButton(routes: Parameters<typeof serverRoutes>[0] = {}) {
    const fake = serverRoutes(routes);
    await renderSignedIn(
        <ExportButton name="programma" html={() => "<p>page</p>"} excelPath={EXCEL_PATH} />);
    return fake;
}

describe("ExportButton", () => {
    beforeEach(() => {
        mockFiles.clear();
        mockMoveFails = false;
        jest.spyOn(Alert, "alert").mockImplementation(() => undefined);
        jest.mocked(printToFileAsync).mockImplementation(async () => {
            mockFiles.set("file:///cache/Print/random.pdf", "pdf");
            return { uri: "file:///cache/Print/random.pdf", numberOfPages: 1 };
        });
    });
    afterEach(() => jest.restoreAllMocks());

    it("warns of the names, and makes nothing before an answer", async () => {
        const fake = await showButton();

        await choose("Άκυρο");

        expect(jest.mocked(Alert.alert).mock.calls[0]?.[1]).toMatch(/ονόματα μαθητών/);
        expect(fake).not.toHaveBeenCalled();
        expect(shareAsync).not.toHaveBeenCalled();
    });

    it("shares a PDF under a name that says what it is, and keeps no copy", async () => {
        const shared = filesWhenShared();
        await showButton();

        await choose("PDF");

        expect(printToFileAsync).toHaveBeenCalledWith(
            expect.objectContaining({ html: "<p>page</p>", width: 842, height: 595 }));
        expect([...shared.keys()]).toEqual(["file:///cache/exports/programma.pdf"]);
        expect(mockFiles.size).toBe(0);
    });

    it("shares the Excel file of the server, asked for with the token", async () => {
        const shared = filesWhenShared();
        const fake = await showButton({ [`GET ${EXCEL_PATH}`]:
            excelAnswer() as unknown as ReturnType<typeof answer> });

        await choose("Excel");

        expect(fake.mock.calls[0][1].headers.Authorization).toBe("Bearer the-token");
        // The server answers 406 to a request that takes nothing but JSON.
        expect(fake.mock.calls[0][1].headers.Accept).toContain("*/*");
        expect(shared).toEqual(new Map([["file:///cache/exports/programma.xlsx", CONTENT]]));
    });

    it("leaves the file on Android until the next one, for the app that reads it", async () => {
        jest.replaceProperty(Platform, "OS", "android");
        filesWhenShared();
        await showButton({ [`GET ${EXCEL_PATH}`]:
            excelAnswer() as unknown as ReturnType<typeof answer> });

        await choose("PDF");
        expect([...mockFiles.keys()]).toEqual(["file:///cache/exports/programma.pdf"]);

        await choose("Excel");
        expect([...mockFiles.keys()]).toEqual(["file:///cache/exports/programma.xlsx"]);
    });

    it("keeps no copy when the PDF cannot be moved, nor when it cannot be shared", async () => {
        jest.replaceProperty(Platform, "OS", "android");
        await showButton();
        mockMoveFails = true;
        await choose("PDF");
        expect(await screen.findByText(/Δεν μπόρεσα να φτιάξω το αρχείο/)).toBeTruthy();
        expect(mockFiles.size).toBe(0);

        mockMoveFails = false;
        jest.mocked(shareAsync).mockRejectedValue(new Error("No app"));
        await choose("PDF");
        expect(await screen.findByText(/Δεν μπόρεσα να φτιάξω το αρχείο/)).toBeTruthy();
        expect(mockFiles.size).toBe(0);
    });

    it("opens nothing when the file is ready after the teacher left the screen", async () => {
        let print: (() => void) | undefined;
        jest.mocked(printToFileAsync).mockImplementation(() => new Promise((resolve) => {
            print = () => {
                mockFiles.set("file:///cache/Print/random.pdf", "pdf");
                resolve({ uri: "file:///cache/Print/random.pdf", numberOfPages: 1 });
            };
        }));
        await showButton();
        await choose("PDF");

        await screen.unmount();
        await act(async () => print?.());

        expect(shareAsync).not.toHaveBeenCalled();
        expect(mockFiles.size).toBe(0);
    });

    it("tells when the server refuses, and when the phone cannot make the file", async () => {
        await showButton({ [`GET ${EXCEL_PATH}`]: answer(500, { code: "SERVER_ERROR" }) });

        await choose("Excel");
        expect(await screen.findByText(/δική μας πλευρά/)).toBeTruthy();

        jest.mocked(printToFileAsync).mockRejectedValue(new Error("No space"));
        await choose("PDF");
        expect(await screen.findByText(/Δεν μπόρεσα να φτιάξω το αρχείο/)).toBeTruthy();
        expect(shareAsync).not.toHaveBeenCalled();
    });
});
