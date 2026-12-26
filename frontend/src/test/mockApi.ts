import { AxiosError, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios';
import api from '@/api/client';

type Reply = { status: number; data?: unknown };
type Handler = Reply | ((config: InternalAxiosRequestConfig) => Reply | Promise<Reply>);

/**
 * Replaces the network layer of the API client, so tests still run the real interceptors.
 * Routes are keyed by method and path, e.g. "GET /listings". A path without a route behaves
 * like a server that cannot be reached. Returns the requests made so far.
 */
export function mockApi(routes: Record<string, Handler>) {
  const requests: InternalAxiosRequestConfig[] = [];

  api.defaults.adapter = async (config) => {
    requests.push(config);
    const handler = routes[routeOf(config)];
    if (!handler) throw new AxiosError('Network Error', AxiosError.ERR_NETWORK, config);

    const { status, data } = typeof handler === 'function' ? await handler(config) : handler;
    const response: AxiosResponse = { status, data, statusText: '', headers: {}, config };
    if (status >= 400) {
      throw new AxiosError(`Request failed with status code ${status}`, undefined, config, null, response);
    }
    return response;
  };

  return {
    /** The requests made to one route, e.g. calls("POST /listings"). */
    calls: (route: string) => requests.filter((config) => routeOf(config) === route),
  };
}

function routeOf(config: InternalAxiosRequestConfig) {
  return `${config.method?.toUpperCase()} ${config.url}`;
}
