// Style and common mistakes, as Checkstyle and PMD do for the backend.
const { defineConfig } = require("eslint/config");
const expoConfig = require("eslint-config-expo/flat");

module.exports = defineConfig([
    expoConfig,
    {
        ignores: ["node_modules/*", ".expo/*", "dist/*"],
    },
    {
        rules: {
            // Never print to the console: a token or a student's data could end up in a log.
            "no-console": "error",
            eqeqeq: "error",
        },
    },
]);
