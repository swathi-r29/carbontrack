import axiosInstance from './axiosInstance';

/**
 * Fetch all alerts for the logged-in user.
 * @returns {Promise<AlertResponse[]>}
 */
export async function getAlerts() {
  const response = await axiosInstance.get('/alerts');
  return response.data;
}

/**
 * Mark a single alert as read.
 * @param {number} alertId
 * @returns {Promise<AlertResponse>}
 */
export async function markAlertAsRead(alertId) {
  const response = await axiosInstance.post(`/alerts/${alertId}/read`);
  return response.data;
}

/**
 * Mark all alerts as read.
 * @returns {Promise<void>}
 */
export async function markAllAlertsAsRead() {
  await axiosInstance.post('/alerts/read-all');
}

/**
 * Delete a single alert.
 * @param {number} alertId
 * @returns {Promise<void>}
 */
export async function deleteAlert(alertId) {
  await axiosInstance.delete(`/alerts/${alertId}`);
}

function languageHeaders() {
  const activeLang = localStorage.getItem('i18nextLng') || navigator.language || 'en';
  return { 'Accept-Language': activeLang };
}

/**
 * Send a real-time test notification email to the current user's email address.
 * @returns {Promise<{ sent: boolean, provider: string, message: string }>}
 */
export async function sendTestEmail() {
  const response = await axiosInstance.post('/alerts/test-email', null, {
    headers: languageHeaders(),
  });
  return response.data;
}

/**
 * Send personalized real-time sustainability suggestions to the current user's email.
 * @returns {Promise<{ sent: boolean, provider: string, message: string }>}
 */
export async function sendSuggestionsEmail() {
  const response = await axiosInstance.post('/alerts/send-suggestions-email', null, {
    headers: languageHeaders(),
  });
  return response.data;
}
