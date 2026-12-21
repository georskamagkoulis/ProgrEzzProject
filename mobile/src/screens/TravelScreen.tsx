import { router } from "expo-router";
import { useState } from "react";

import { useLoad, useSave } from "../api/hooks";
import { Readiness, Region, TravelTime, TravelTimes } from "../api/types";
import { useSession } from "../auth/session";
import { Button, ErrorText, Loading, Paragraph, Screen } from "../ui/components";
import { Section, Stepper } from "../ui/inputs";

/** Where the stepper of a trip starts, once the teacher chooses to time it. */
const FIRST_GUESS_MINUTES = 15;

/** A trip on the routes; minutes null until the teacher times it, and then it is saved. */
interface Trip {
    regionId: number;
    otherRegionId: number;
    minutes: number | null;
}

/**
 * The trips already timed, and those the readiness report says are missing. The report
 * names the regions; their ids come from the list of regions, where names are unique.
 */
export function tripsToShow(saved: TravelTime[], report: Readiness, regions: Region[]): Trip[] {
    const idByName = new Map(regions.map((region) => [region.name, region.id]));
    const missing = report.missingTravelTimes.flatMap((pair) => {
        const regionId = idByName.get(pair.region);
        const otherRegionId = idByName.get(pair.otherRegion);
        return regionId === undefined || otherRegionId === undefined
            ? []
            : [{ regionId, otherRegionId, minutes: null }];
    });
    return [...missing, ...saved];
}

/** Average minutes between two regions, in either direction, for every trip of the routes. */
export default function TravelScreen() {
    const saved = useLoad<TravelTimes>("/api/travel-times");
    const readiness = useLoad<Readiness>("/api/readiness");
    const regions = useLoad<Region[]>("/api/regions");
    if (saved.data === undefined || readiness.data === undefined || regions.data === undefined) {
        return <Loading error={saved.error ?? readiness.error ?? regions.error}
            onRetry={() => void Promise.all([saved.reload(), readiness.reload(),
                regions.reload()])} />;
    }
    return <TravelEditor regions={regions.data}
        initial={tripsToShow(saved.data.travelTimes, readiness.data, regions.data)} />;
}

function TravelEditor({ initial, regions }: { initial: Trip[]; regions: Region[] }) {
    const { call } = useSession();
    const { saving, problems, error, save, forget } = useSave();
    const [trips, setTrips] = useState(initial);
    const nameOf = new Map(regions.map((region) => [region.id, region.name]));

    function setMinutes(index: number, minutes: number) {
        forget();
        setTrips((current) => current.map((trip, i) => (i === index ? { ...trip, minutes } : trip)));
    }

    async function store() {
        // Only the trips with a time: the others stay on the list of what is missing.
        const travelTimes = trips.flatMap(({ regionId, otherRegionId, minutes }) =>
            (minutes === null ? [] : [{ regionId, otherRegionId, minutes }]));
        if (await save(() => call("PUT", "/api/travel-times", { travelTimes }))) {
            router.back();
        }
    }

    return (
        <Screen>
            <Paragraph>
                Πόσα λεπτά κάνεις κατά μέσο όρο από τη μία περιοχή στην άλλη. Το πρόγραμμα
                αφήνει πάντα αρκετό χρόνο για τη διαδρομή.
            </Paragraph>
            {trips.length === 0 && (
                <Paragraph>
                    Δεν χρειάζεται ακόμα κανένας χρόνος: όλοι οι μαθητές σου είναι στην ίδια
                    περιοχή.
                </Paragraph>
            )}
            {trips.map((trip, i) => (
                <Section key={`${trip.regionId}-${trip.otherRegionId}`}
                    title={`${nameOf.get(trip.regionId) ?? "?"} – ${nameOf.get(trip.otherRegionId) ?? "?"}`}
                    hint={trip.minutes === null
                        ? "Δεν έχεις βάλει ακόμα χρόνο. Χωρίς αυτόν, το πρόγραμμα δεν φτιάχνεται."
                        : undefined}>
                    {trip.minutes === null
                        ? <Button title="Βάλε χρόνο" secondary
                            onPress={() => setMinutes(i, FIRST_GUESS_MINUTES)} />
                        : <Stepper label="Χρόνος" value={trip.minutes} min={5} max={180}
                            step={5} onChange={(minutes) => setMinutes(i, minutes)}
                            format={(minutes) => `${minutes} λεπτά`} />}
                    {problems[`travelTimes[${i}].minutes`] !== undefined && (
                        <ErrorText>{problems[`travelTimes[${i}].minutes`] ?? ""}</ErrorText>
                    )}
                </Section>
            ))}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            {trips.length > 0 && (
                <Button title="Αποθήκευση" onPress={() => void store()} busy={saving} />
            )}
        </Screen>
    );
}
