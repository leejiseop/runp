import client from "./client";

/**
 * 자치구 목록 (서울 25개 자치구, 가나다순)
 * @returns {locations:[{locationCode, locationName}]}
 */
export const getLocations = () => client.get('/api/locations')