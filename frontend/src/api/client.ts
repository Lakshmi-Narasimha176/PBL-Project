import { appConfig } from '../config/environment';

export interface ServiceHealth {
  status: string;
  service: string;
}

export async function getBackendHealth(signal?: AbortSignal): Promise<ServiceHealth> {
  const response = await fetch(`${appConfig.apiBaseUrl}/health`, {
    headers: { Accept: 'application/json' },
    signal,
  });
  if (!response.ok) throw new Error('Backend health check failed');
  return response.json() as Promise<ServiceHealth>;
}
