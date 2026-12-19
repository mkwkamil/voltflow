import type {
  CompareScenariosRequest,
  DailyScheduleResponse,
  ExportFormat,
  HistoricalStatisticsResponse,
  MarketPricesResponse,
  OptimizeScheduleRequest,
  ProblemDetail,
  ProfileResponse,
  SaveProfileRequest,
  ScenarioComparisonResponse,
} from './types';

const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL as string | undefined
)?.replace(/\/$/, '') ?? 'http://localhost:8080';

/**
 * Typed API error wrapping RFC 7807 ProblemDetail returned by the VoltFlow backend.
 */
export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly detail: string;
  readonly field?: string;
  readonly source?: string;
  readonly fieldErrors?: Record<string, string>;
  readonly problem?: ProblemDetail;

  constructor(status: number, problem?: ProblemDetail, fallbackMessage?: string) {
    const title = problem?.title ?? `HTTP ${status}`;
    const detail = problem?.detail ?? fallbackMessage ?? 'Wystąpił nieoczekiwany błąd komunikacji z serwerem.';
    super(detail);
    this.name = 'ApiError';
    this.status = status;
    this.title = title;
    this.detail = detail;
    this.field = problem?.field;
    this.source = problem?.source;
    this.fieldErrors = problem?.errors;
    this.problem = problem;
  }
}

async function parseErrorResponse(response: Response): Promise<ApiError> {
  try {
    const body = (await response.json()) as ProblemDetail;
    return new ApiError(response.status, body, response.statusText);
  } catch {
    return new ApiError(response.status, undefined, response.statusText || 'Błąd serwera');
  }
}

async function requestJson<T>(path: string, init?: RequestInit): Promise<T> {
  const url = `${API_BASE_URL}${path}`;
  let response: Response;
  try {
    response = await fetch(url, {
      ...init,
      headers: {
        Accept: 'application/json',
        ...(init?.body ? { 'Content-Type': 'application/json' } : {}),
        ...init?.headers,
      },
    });
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Brak połączenia z backendem';
    throw new ApiError(0, { title: 'Błąd sieci', detail: `Nie można połączyć z ${API_BASE_URL}: ${message}` });
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  return (await response.json()) as T;
}

function extractFilename(contentDisposition: string | null, fallback: string): string {
  if (!contentDisposition) {
    return fallback;
  }
  const match = /filename\*?=(?:UTF-8'')?"?([^";\n]+)"?/i.exec(contentDisposition);
  return match?.[1] ? decodeURIComponent(match[1]) : fallback;
}

// --- Profiles API ---

export function listProfiles(): Promise<ProfileResponse[]> {
  return requestJson<ProfileResponse[]>('/api/v1/profiles');
}

export function getProfile(id: string): Promise<ProfileResponse> {
  return requestJson<ProfileResponse>(`/api/v1/profiles/${encodeURIComponent(id)}`);
}

export function createProfile(payload: SaveProfileRequest): Promise<ProfileResponse> {
  return requestJson<ProfileResponse>('/api/v1/profiles', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function updateProfile(id: string, payload: SaveProfileRequest): Promise<ProfileResponse> {
  return requestJson<ProfileResponse>(`/api/v1/profiles/${encodeURIComponent(id)}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export async function deleteProfile(id: string): Promise<void> {
  const url = `${API_BASE_URL}/api/v1/profiles/${encodeURIComponent(id)}`;
  let response: Response;
  try {
    response = await fetch(url, { method: 'DELETE' });
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Brak połączenia z backendem';
    throw new ApiError(0, { title: 'Błąd sieci', detail: `Nie można połączyć z ${API_BASE_URL}: ${message}` });
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }
}

// --- Schedules & Comparison API ---

export function optimizeSchedule(payload: OptimizeScheduleRequest): Promise<DailyScheduleResponse> {
  return requestJson<DailyScheduleResponse>('/api/v1/schedules/optimize', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function getSchedule(id: string): Promise<DailyScheduleResponse> {
  return requestJson<DailyScheduleResponse>(`/api/v1/schedules/${encodeURIComponent(id)}`);
}

export function listSchedules(
  profileId: string,
  from: string,
  to: string,
): Promise<DailyScheduleResponse[]> {
  const params = new URLSearchParams({ profileId, from, to });
  return requestJson<DailyScheduleResponse[]>(`/api/v1/schedules?${params.toString()}`);
}

export async function deleteSchedule(id: string): Promise<void> {
  const url = `${API_BASE_URL}/api/v1/schedules/${encodeURIComponent(id)}`;
  let response: Response;
  try {
    response = await fetch(url, { method: 'DELETE' });
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Brak połączenia z backendem';
    throw new ApiError(0, { title: 'Błąd sieci', detail: `Nie można połączyć z ${API_BASE_URL}: ${message}` });
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }
}

export async function deleteSchedulesByProfile(profileId: string): Promise<void> {
  const params = new URLSearchParams({ profileId });
  const url = `${API_BASE_URL}/api/v1/schedules?${params.toString()}`;
  let response: Response;
  try {
    response = await fetch(url, { method: 'DELETE' });
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Brak połączenia z backendem';
    throw new ApiError(0, { title: 'Błąd sieci', detail: `Nie można połączyć z ${API_BASE_URL}: ${message}` });
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }
}

export function compareScenarios(
  payload: CompareScenariosRequest,
): Promise<ScenarioComparisonResponse> {
  return requestJson<ScenarioComparisonResponse>('/api/v1/schedules/compare', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function downloadScheduleExport(
  scheduleId: string,
  format: ExportFormat,
): Promise<string> {
  const params = new URLSearchParams({ format });
  const url = `${API_BASE_URL}/api/v1/schedules/${encodeURIComponent(scheduleId)}/export?${params.toString()}`;

  let response: Response;
  try {
    response = await fetch(url);
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Brak połączenia z backendem';
    throw new ApiError(0, { title: 'Błąd sieci', detail: `Nie można pobrać eksportu: ${message}` });
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const ext = format === 'CSV' ? 'csv' : 'json';
  const filename = extractFilename(
    response.headers.get('Content-Disposition'),
    `voltflow-schedule-${scheduleId}.${ext}`,
  );
  const blob = await response.blob();
  const objectUrl = URL.createObjectURL(blob);

  const link = document.createElement('a');
  link.href = objectUrl;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(objectUrl);

  return filename;
}

// --- Market Prices API ---

export function getMarketPrices(
  date: string,
  profileId?: string,
): Promise<MarketPricesResponse> {
  const params = new URLSearchParams({ date });
  if (profileId) {
    params.set('profileId', profileId);
  }
  return requestJson<MarketPricesResponse>(`/api/v1/market/prices?${params.toString()}`);
}

// --- Historical Statistics API ---

export function getHistoricalStatistics(
  profileId: string,
  from: string,
  to: string,
): Promise<HistoricalStatisticsResponse> {
  const params = new URLSearchParams({ profileId, from, to });
  return requestJson<HistoricalStatisticsResponse>(`/api/v1/statistics?${params.toString()}`);
}
