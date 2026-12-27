import { handleVodInfo, type TwitchEnv } from '../../lib/twitchApi.ts';

export const onRequest = (context: { request: Request; env: TwitchEnv }): Promise<Response> => {
  return handleVodInfo(context.request, context.env);
};
