import test from "node:test";
import assert from "node:assert/strict";
import { mergeStoreState } from "./store-merge.js";

test("keeps independent account additions from two sessions", () => {
  const base = { staff: [{ id: "a", username: "A", role: "helper" }], ownerPassword: null };
  const desired = { staff: [...base.staff, { id: "b", username: "B", role: "helper" }], ownerPassword: null };
  const remote = { staff: [...base.staff, { id: "c", username: "C", role: "helper" }], ownerPassword: null };
  const merged = mergeStoreState(base, desired, remote);
  assert.deepEqual(merged.staff.map(user => user.id).sort(), ["a", "b", "c"]);
});

test("rejects stale removal after a concurrent account change", () => {
  const base = { staff: [{ id: "a", username: "A", role: "helper" }], ownerPassword: null };
  const desired = { staff: [], ownerPassword: null };
  const remote = { staff: [{ id: "a", username: "A", role: "senior_helper" }], ownerPassword: null };
  assert.throws(() => mergeStoreState(base, desired, remote));
});

test("rejects stale changes after an account has been removed elsewhere", () => {
  const base = { staff: [{ id: "a", username: "A", role: "helper" }], ownerPassword: null };
  const desired = { staff: [{ id: "a", username: "A", role: "senior_helper" }], ownerPassword: null };
  const remote = { staff: [], ownerPassword: null };
  assert.throws(() => mergeStoreState(base, desired, remote));
});
