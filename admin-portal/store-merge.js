export function cloneStoreState(state) { return structuredClone(state); }
function sameValue(a, b) { return JSON.stringify(a) === JSON.stringify(b); }
export function mergeStoreState(base, desired, remote) {
  const merged = cloneStoreState(remote);
  const remoteById = new Map(merged.staff.map(user => [user.id, user]));
  const baseById = new Map(base.staff.map(user => [user.id, user]));
  const desiredById = new Map(desired.staff.map(user => [user.id, user]));
  for (const [id, before] of baseById) {
    const wanted = desiredById.get(id);
    const current = remoteById.get(id);
    if (!wanted) {
      if (!current) continue;
      if (!sameValue(current, before)) throw new Error("Сотрудник был изменён в другой сессии.");
      merged.staff = merged.staff.filter(user => user.id !== id);
      remoteById.delete(id);
      continue;
    }
    if (sameValue(wanted, before)) continue;
    if (!current) throw new Error("Сотрудник был удалён в другой сессии.");
    if (sameValue(current, before)) {
      const index = merged.staff.findIndex(user => user.id === id);
      merged.staff[index] = cloneStoreState(wanted);
      remoteById.set(id, merged.staff[index]);
    } else if (!sameValue(current, wanted)) {
      throw new Error("Данные сотрудника изменились в другой сессии.");
    }
  }
  for (const [id, wanted] of desiredById) {
    if (baseById.has(id)) continue;
    const current = remoteById.get(id);
    if (!current) {
      merged.staff.push(cloneStoreState(wanted));
      remoteById.set(id, wanted);
    } else if (!sameValue(current, wanted)) {
      throw new Error("Совпал идентификатор нового сотрудника.");
    }
  }
  if (!sameValue(desired.ownerPassword, base.ownerPassword)) {
    if (sameValue(remote.ownerPassword, base.ownerPassword)) merged.ownerPassword = cloneStoreState(desired.ownerPassword);
    else if (!sameValue(remote.ownerPassword, desired.ownerPassword)) throw new Error("Конфликт изменения пароля владельца.");
  }
  const baseAudit = base.auditLog || [];
  const desiredAudit = desired.auditLog || baseAudit;
  const remoteAudit = remote.auditLog || [];
  const remoteAuditIds = new Set(remoteAudit.map(event => event.id));
  const appendedAudit = desiredAudit.filter(event => !baseAudit.some(previous => previous.id === event.id) && !remoteAuditIds.has(event.id));
  merged.auditLog = [...remoteAudit, ...appendedAudit].slice(-500);
  return merged;
}
