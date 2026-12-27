import { handleChatPage, type TwitchEnv } from '../../lib/twitchApi.ts';

export const onRequest = (context: { request: Request; env: TwitchEnv }): Promise<Response> => {
  return handleChatPage(context.request, context.env);
};
