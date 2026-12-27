import { handleQualities, type TwitchEnv } from '../../lib/twitchApi.ts';

export const onRequest = (context: { request: Request; env: TwitchEnv }): Promise<Response> => {
  return handleQualities(context.request, context.env);
};
