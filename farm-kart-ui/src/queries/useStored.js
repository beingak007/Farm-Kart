import { useCallback, useState } from 'react';

function read(key, fallback) {
  try {
    return JSON.parse(localStorage.getItem(key)) ?? fallback;
  } catch {
    return fallback;
  }
}

/** State kept in localStorage. Give each user their own key. */
export function useStored(key, fallback) {
  const [value, setValue] = useState(() => read(key, fallback));
  const update = useCallback(
    (next) => {
      const resolved = typeof next === 'function' ? next(read(key, fallback)) : next;
      localStorage.setItem(key, JSON.stringify(resolved));
      setValue(resolved);
    },
    // fallback is only a default; it must not recreate the setter on each render
    [key] // eslint-disable-line react-hooks/exhaustive-deps
  );
  return [value, update];
}
