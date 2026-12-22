import { useEffect } from "react";

/**
 * A stand-in for expo-router in tests, which render screens without a navigator: navigation
 * is recorded, and a screen "comes into view" once, when it is first shown (and again when
 * its focus effect changes).
 */
export const router = { push: jest.fn(), back: jest.fn(), replace: jest.fn() };

export const params: { id?: string } = {};

export const expoRouter = {
    router,
    useLocalSearchParams: () => params,
    // As the real one, the effect runs again when its callback changes.
    useFocusEffect: (effect: () => void | (() => void)) => {
        useEffect(effect, [effect]);
    },
};
