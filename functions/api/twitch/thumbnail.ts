import { handleThumbnailProxy } from '../../lib/twitchApi.ts';

export const onRequest = (context: { request: Request }): Promise<Response> => {
  return handleThumbnailProxy(context.request);
};
