import { handleHlsProxy } from '../../lib/twitchApi.ts';

export const onRequest = (context: { request: Request }): Promise<Response> => {
  return handleHlsProxy(context.request);
};
