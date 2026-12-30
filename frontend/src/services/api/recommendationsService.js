import axiosInstance from '@/config/axiosConfig';

class RecommendationsService {
  async getRecommendations(language) {
    const config = language
      ? { headers: { 'Accept-Language': language } }
      : undefined;
    const { data } = await axiosInstance.get('/analytics/recommendations', config);
    return data;
  }
}

export default new RecommendationsService();
