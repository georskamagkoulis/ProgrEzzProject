import { useEffect } from "react";

/**
 * A stand-in for expo-router in tests, which render screens without a navigator: navigation
 * is recorded, and a screen "comes into view" once, when it is first shown.
 */
export const router = { push: jest.fn(), back: jest.fn(), replace: jest.fn() };

export const params: { id?: string } = {};

export const expoRouter = {
    router,
    useLocalSearchParams: () => params,
    useFocusEffect: (effect: () => void) => {
        // eslint-disable-next-line react-hooks/exhaustive-deps
        useEffect(effect, []);
    },
};
