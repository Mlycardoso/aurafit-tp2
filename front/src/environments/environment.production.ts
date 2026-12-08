// Build de produção (VPS local e nuvem): o Nginx encaminha /api ao backend.
export const environment = {
  production: true,
  apiBaseUrl: '/api',
};
