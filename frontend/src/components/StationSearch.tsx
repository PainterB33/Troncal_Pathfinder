import { useEffect, useId, useState, type ChangeEvent, type KeyboardEvent } from 'react';
import { api, type StationSuggestion } from '../api/client';

interface StationSearchProps {
  field: 'origin' | 'destination';
  active: boolean;
  label: string;
  selected: StationSuggestion | null;
  placeholder: string;
  clearLabel: string;
  searchingLabel: string;
  noResultsLabel: string;
  errorLabel: string;
  onSelect: (station: StationSuggestion | null) => void;
  onFocus: () => void;
}

export default function StationSearch({
  field,
  active,
  label,
  selected,
  placeholder,
  clearLabel,
  searchingLabel,
  noResultsLabel,
  errorLabel,
  onSelect,
  onFocus,
}: StationSearchProps) {
  const id = useId();
  const listId = `${id}-suggestions`;
  const [query, setQuery] = useState('');
  const [suggestions, setSuggestions] = useState<StationSuggestion[]>([]);
  const [open, setOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const [searching, setSearching] = useState(false);
  const [searchError, setSearchError] = useState(false);
  const visibleValue = selected?.name ?? query;

  useEffect(() => {
    if (selected) {
      setQuery(selected.name);
      setOpen(false);
      setSuggestions([]);
      setActiveIndex(-1);
    }
  }, [selected]);

  useEffect(() => {
    const normalizedQuery = query.trim();
    if (!open || normalizedQuery.length === 0 || selected) {
      setSuggestions([]);
      setSearching(false);
      setSearchError(false);
      return;
    }

    const controller = new AbortController();
    setSearching(true);
    setSearchError(false);
    const timer = window.setTimeout(() => {
      api.stations(normalizedQuery, controller.signal)
        .then((results) => {
          setSuggestions(results);
          setActiveIndex(-1);
        })
          .catch(() => {
          if (controller.signal.aborted) return;
          setSuggestions([]);
          setSearchError(true);
        })
        .finally(() => {
          if (!controller.signal.aborted) setSearching(false);
        });
    }, 180);

    return () => {
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [open, query, selected]);

  function selectStation(station: StationSuggestion) {
    setQuery(station.name);
    setSuggestions([]);
    setOpen(false);
    setActiveIndex(-1);
    onSelect(station);
  }

  function handleChange(event: ChangeEvent<HTMLInputElement>) {
    const nextQuery = event.currentTarget.value;
    setQuery(nextQuery);
    setOpen(true);
    setActiveIndex(-1);
    setSuggestions([]);
    setSearchError(false);
    onSelect(null);
  }

  function handleKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      setOpen(true);
      setActiveIndex((index) => Math.min(index + 1, suggestions.length - 1));
    } else if (event.key === 'ArrowUp' && suggestions.length > 0) {
      event.preventDefault();
      setActiveIndex((index) => Math.max(index - 1, 0));
    } else if (event.key === 'Enter' && activeIndex >= 0 && suggestions[activeIndex]) {
      event.preventDefault();
      selectStation(suggestions[activeIndex]);
    } else if (event.key === 'Escape') {
      setOpen(false);
      setActiveIndex(-1);
    }
  }

  const statusMessage = searching ? searchingLabel : searchError ? errorLabel
    : open && query.trim().length > 0 && suggestions.length === 0 ? noResultsLabel : '';

  return (
    <div className={`station-search station-search--${field}`} data-active={active}>
      <span className="field-marker" aria-hidden="true" />
      <div className="station-search__content">
        <label className="field-label" htmlFor={`${id}-input`}>{label}</label>
        <div className="station-search__input-wrap">
          <input
            id={`${id}-input`}
            type="text"
            role="combobox"
            aria-autocomplete="list"
            aria-expanded={open && suggestions.length > 0}
            aria-controls={listId}
            aria-activedescendant={activeIndex >= 0 ? `${listId}-option-${activeIndex}` : undefined}
            aria-busy={searching}
            autoComplete="off"
            value={visibleValue}
            placeholder={placeholder}
            onChange={handleChange}
            onFocus={() => { onFocus(); setOpen(true); }}
            onKeyDown={handleKeyDown}
            onBlur={() => setOpen(false)}
          />
          {selected && (
            <button
              type="button"
              className="station-search__clear"
              aria-label={`${clearLabel}: ${selected.name}`}
              onPointerDown={(event) => event.preventDefault()}
              onClick={() => { setQuery(''); setOpen(false); onSelect(null); }}
            >
              <span aria-hidden="true">×</span>
            </button>
          )}
        </div>
        {statusMessage && <span className="station-search__status" role="status">{statusMessage}</span>}
        <ul
          className="station-search__suggestions"
          id={listId}
          role="listbox"
          aria-label={label}
          hidden={!open || suggestions.length === 0}
        >
          {suggestions.map((station, index) => (
            <li
              id={`${listId}-option-${index}`}
              key={station.id}
              role="option"
              aria-selected={index === activeIndex}
              onPointerDown={(event) => event.preventDefault()}
              onMouseEnter={() => setActiveIndex(index)}
              onClick={() => selectStation(station)}
            >
              <span className="station-search__suggestion-code">{station.id}</span>
              <span>{station.name}</span>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}
