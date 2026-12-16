import { describe, it, expect, beforeEach, afterEach } from 'bun:test';
import { createSpraying, deleteSpraying, getSprayings, updateSpraying } from './spraying';

describe('spraying API', () => {
    const originalFetch = globalThis.fetch;
    let calls: { url: string; init?: RequestInit }[] = [];

    beforeEach(() => {
        calls = [];
    });

    afterEach(() => {
        globalThis.fetch = originalFetch;
    });

    it('creates, lists, updates, and deletes completed sprayings', async () => {
        const responses = [
            new Response(
                JSON.stringify({
                    id: 'sp-1',
                    fieldId: 'f-1',
                    equipmentId: 'eq-1',
                    substanceId: 's-1',
                    sprayingDate: '2026-05-01T10:00:00.000Z',
                    quantity: 12,
                    due: '2026-05-01T12:00:00.000Z',
                }),
                { status: 200 },
            ),
            new Response(
                JSON.stringify([
                    {
                        id: 'sp-1',
                        fieldId: 'f-1',
                        equipmentId: 'eq-1',
                        substanceId: 's-1',
                        sprayingDate: '2026-05-01T10:00:00.000Z',
                        quantity: 12,
                        due: '2026-05-01T12:00:00.000Z',
                    },
                ]),
                { status: 200 },
            ),
            new Response(
                JSON.stringify({
                    id: 'sp-1',
                    fieldId: 'f-1',
                    equipmentId: 'eq-1',
                    substanceId: 's-1',
                    sprayingDate: '2026-05-01T10:00:00.000Z',
                    quantity: 15,
                    due: '2026-05-01T12:00:00.000Z',
                }),
                { status: 200 },
            ),
            new Response(null, { status: 204 }),
        ];

        globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
            calls.push({ url: String(input), init });
            return responses.shift()!;
        }) as unknown as typeof fetch;

        const created = await createSpraying({
            fieldId: 'f-1',
            equipmentId: 'eq-1',
            substanceId: 's-1',
            sprayingDate: '2026-05-01',
            quantity: 12,
            due: '2026-05-01',
        });

        const postBody = JSON.parse(String(calls[0]?.init?.body ?? '{}'));
        expect(postBody.sprayingDate).toBe('2026-05-01T12:00:00.000Z');
        expect(postBody.due).toBe('2026-05-01T12:00:00.000Z');
        expect(created.quantity).toBe(12);

        const list = await getSprayings();
        expect(list).toHaveLength(1);
        expect(list[0]?.sprayingDate).toBe('2026-05-01T10:00:00.000Z');

        const updated = await updateSpraying('sp-1', {
            fieldId: 'f-1',
            equipmentId: 'eq-1',
            substanceId: 's-1',
            sprayingDate: '2026-05-01T10:00:00.000Z',
            quantity: 15,
            due: '2026-05-01T12:00:00.000Z',
        });
        expect(updated.quantity).toBe(15);

        await deleteSpraying('sp-1');
        expect(calls.at(-1)?.init?.method).toBe('DELETE');
    });
});
