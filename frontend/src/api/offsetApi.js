import axiosInstance from './axiosInstance';

export async function getOffsetProjects() {
  const { data } = await axiosInstance.get('/offsets/projects');
  return Array.isArray(data) ? data : [];
}

export async function getOffsetSummary() {
  const { data } = await axiosInstance.get('/offsets/summary');
  return data;
}

export async function createOffsetCommitment({ projectCode, units, idempotencyKey }) {
  const { data } = await axiosInstance.post('/offsets/commitments', {
    projectCode,
    units: Number(units),
    idempotencyKey,
  });
  return data;
}

export async function deleteOffsetCommitment(id) {
  await axiosInstance.delete(`/offsets/commitments/${id}`);
}

export async function claimOffsetDailyBonus() {
  const { data } = await axiosInstance.post('/offsets/daily-bonus');
  return data;
}

export async function getOrganisationOffsetSummary() {
  const { data } = await axiosInstance.get('/offsets/organisation-summary');
  return data;
}
