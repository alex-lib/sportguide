import axios from 'axios';
import { API_BASE_URL, API_ENDPOINTS } from '../config/api.js';

class ApiService {
  constructor() {
    this.api = axios.create({
      baseURL: API_BASE_URL,
      headers: {
        'Content-Type': 'application/json',
      },
      paramsSerializer: { indexes: null },
    });

    // Load token from localStorage on initialization
    this.token = localStorage.getItem('auth_token');
    if (this.token) {
      this.setAuthToken(this.token);
    }

    // Add request interceptor to include token
    this.api.interceptors.request.use(
      (config) => {
        if (this.token) {
          config.headers.Authorization = `Bearer ${this.token}`;
        }
        return config;
      },
      (error) => Promise.reject(error)
    );

   this.api.interceptors.response.use(
     (response) => response,
     (error) => {
        if (error.response?.status === 401) {
            this.clearAuth();
            console.warn('Unauthorized, restarting auth flow');
            window.location.reload();
        }
        return Promise.reject(error);
      }
    );
}

    // Add response interceptor to handle errors
//    this.api.interceptors.response.use(
//      (response) => response,
//      (error) => {
//        if (error.response?.status === 401) {
//          // Token expired or invalid
//          this.clearAuth();
//          window.location.reload();
//        }
//        return Promise.reject(error);
//      }
//    );
//  }

  setAuthToken(token) {
    this.token = token;
    localStorage.setItem('auth_token', token);
    this.api.defaults.headers.common['Authorization'] = `Bearer ${token}`;
  }

  clearAuth() {
    this.token = null;
    localStorage.removeItem('auth_token');
    delete this.api.defaults.headers.common['Authorization'];
  }

  // Authentication
  async authenticateTelegram(initData) {
    const response = await this.api.post(
      API_ENDPOINTS.AUTH.TELEGRAM,
      { initData }
    );
    this.setAuthToken(response.data.token);
    return response.data;
  }

  // Events
  async getNotificationPreferences() {
    const response = await this.api.get(API_ENDPOINTS.NOTIFICATION_SETTINGS);
    return response.data;
  }

  async updateNotificationPreferences(preferences) {
    const response = await this.api.put(API_ENDPOINTS.NOTIFICATION_SETTINGS, preferences);
    return response.data;
  }

  async getEvents(filter) {
    const response = await this.api.get(API_ENDPOINTS.EVENTS, {
      params: filter,
    });
    return response.data;
  }

  async getEventPermissions() {
    return (await this.api.get(`${API_ENDPOINTS.EVENTS}/permissions`)).data;
  }

  async getEventForEditing(id) {
    return (await this.api.get(`${API_ENDPOINTS.EVENTS}/${id}`)).data;
  }

  async updateEvent(id, data) {
    return (await this.api.put(`${API_ENDPOINTS.EVENTS}/${id}`, data)).data;
  }

  // Administration of places and coaches.
  catalogUrl(catalog) {
    if (catalog === 'events') return API_ENDPOINTS.EVENTS;
    return catalog === 'places' ? API_ENDPOINTS.PLACES : API_ENDPOINTS.COACHES;
  }

  async getCatalogPermissions(catalog) {
    return (await this.api.get(`${this.catalogUrl(catalog)}/permissions`)).data;
  }

  async getCatalogItem(catalog, id) {
    return (await this.api.get(`${this.catalogUrl(catalog)}/${id}`)).data;
  }

  async getCoachProfile(id) {
    return (await this.api.get(`${API_ENDPOINTS.COACHES}/${encodeURIComponent(id)}/profile`)).data;
  }

  async submitCatalog(catalog, data, photo, { admin, id, version } = {}) {
    let url = '/api/submissions/' + catalog;
    const params = {};
    if (id) {
      url += '/' + id;
      params.version = version;
    } else if (admin) {
      url = catalog === 'events' ? API_ENDPOINTS.EVENTS : url + '/publish';
      if (catalog === 'coaches') {
        const { monthsForSubscriptionToBeCoach, ...form } = data;
        params.months = monthsForSubscriptionToBeCoach;
        data = form;
      }
    }
    if (catalog === 'events') return this.api.post(url, data);
    const body = new FormData();
    body.append('data', new Blob([JSON.stringify(data)], { type: 'application/json' }));
    if (photo) body.append('photo', photo, 'photo.jpg');
    return this.api.post(url, body, { params, headers: { 'Content-Type': undefined } });
  }

  async saveCatalogItem(catalog, id, data, photo) {
    let body = data;
    let config = {};
    if (catalog === 'coaches') {
      body = new FormData();
      body.append('data', new Blob([JSON.stringify(data)], { type: 'application/json' }));
      if (photo) body.append('photo', photo);
      config = { headers: { 'Content-Type': undefined } };
    }
    const url = `${this.catalogUrl(catalog)}${id ? `/${id}` : ''}`;
    return (await this.api.request({ ...config, url, method: id ? 'put' : 'post', data: body })).data;
  }

  async deleteCatalogItem(catalog, id) {
    await this.api.delete(`${this.catalogUrl(catalog)}/${id}`);
  }

  async uploadCatalogPhoto(catalog, id, photo) {
    const body = new FormData();
    body.append('file', photo);
    await this.api.post(`${this.catalogUrl(catalog)}/${id}/photo`, body, { headers: { 'Content-Type': undefined } });
  }

  async deleteCatalogPhoto(catalog, id) {
    await this.api.delete(`${this.catalogUrl(catalog)}/${id}/photo`);
  }

  async getCatalogPhoto(catalog, photoUrl) {
    return (await this.api.get(`${this.catalogUrl(catalog)}/photo`, { params: { photoUrl }, responseType: 'blob' })).data;
  }

  // Places
  async getPlaces(filter) {
    const response = await this.api.get(API_ENDPOINTS.PLACES, {
      params: filter,
    });
    return response.data;
  }

  async getPhoto(photoUrl) {
    const response = await this.api.get(API_ENDPOINTS.PLACES_PHOTO, {
      params: { photoUrl },
      responseType: 'blob',
    });
    return response.data;
  }

  // Joint Trainings
  async getJointTrainings(filter = {}) {
    const response = await this.api.get(
      API_ENDPOINTS.JOINT_TRAININGS,
      { params: filter }
    );
    return response.data;
  }

  async createJointTraining(data) {
    return (await this.api.post(API_ENDPOINTS.JOINT_TRAININGS, data)).data;
  }

  async updateJointTraining(id, data) {
    return (await this.api.put(`${API_ENDPOINTS.JOINT_TRAININGS}/${id}`, data)).data;
  }

  async deleteJointTraining(id) {
    await this.api.delete(`${API_ENDPOINTS.JOINT_TRAININGS}/${id}`);
  }

  // Coaches
  async getCoaches(filter = {}) {
    const response = await this.api.get(API_ENDPOINTS.COACHES, {
      params: filter,
    });
    return response.data;
  }

  async getMyCoach() {
    return (await this.api.get('/api/submissions/coaches/mine')).data;
  }

  async getMyCoachForm(id) {
    return (await this.api.get('/api/submissions/coaches/' + id + '/edit')).data;
  }

  async coachReviews() {
    return (await this.api.get('/api/submissions/coaches/reviews')).data;
  }

  async reviewPhoto(id) {
    return (await this.api.get('/api/submissions/coaches/reviews/' + id + '/photo', { responseType: 'blob' })).data;
  }

  decideCoach(id, approve, reason) {
    return this.api.post('/api/submissions/coaches/reviews/' + id, { approve, reason });
  }

  async assistant() {
    return (await this.api.get(API_ENDPOINTS.ASSISTANT)).data;
  }

  updateAssistant(action) {
    return this.api.post(API_ENDPOINTS.ASSISTANT, null, { params: { action } });
  }


}

export const apiService = new ApiService();
