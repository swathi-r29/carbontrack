import axiosInstance from './axiosInstance';

/**
 * User API service
 *
 * NOTE: The UserController is currently empty on the backend.
 * These stubs follow the expected contract so the frontend is
 * ready to plug in as soon as the backend endpoints are wired up.
 *
 * Backend (planned):
 *   GET  /api/users/me          → UserProfileResponse
 *   PUT  /api/users/me          → UserProfileResponse
 */

/**
 * Fetch the currently authenticated user's profile.
 * @returns {Promise<UserProfile>}
 */
export async function getMyProfile() {
  const response = await axiosInstance.get('/users/profile');
  return response.data;
}

/**
 * Update the currently authenticated user's profile.
 * @param {{ username?: string, email?: string, sustainabilityPreferences?: object }} data
 * @returns {Promise<UserProfile>}
 */
export async function updateMyProfile(data) {
  const response = await axiosInstance.put('/users/profile', data);
  return response.data;
}

/**
 * Upload user avatar
 * @param {File} file
 * @returns {Promise<UserProfile>}
 */
export async function uploadAvatar(file) {
  const formData = new FormData();
  formData.append('file', file);

  const response = await axiosInstance.post('/users/me/avatar', formData, {
    headers: {
      'Content-Type': undefined,
    },
  });
  return response.data;
}

/**
 * Change the user's password.
 * @param {{ currentPassword: string, newPassword: string }} data
 * @returns {Promise<void>}
 */
export async function changeUserPassword(data) {
  const response = await axiosInstance.post('/users/change-password', data);
  return response.data;
}

/**
 * Persist the user's active UI language so real-time emails match their language.
 * @param {string} language
 * @returns {Promise<{ language: string }>}
 */
export async function updateUserLanguage(language) {
  const response = await axiosInstance.put('/users/language', { language });
  return response.data;
}

/**
 * @typedef {{
 *   id: number,
 *   username: string,
 *   email: string,
 *   role: string,
 *   organisation?: { id: number, name: string },
 *   sustainabilityPreferences?: object
 * }} UserProfile
 */
