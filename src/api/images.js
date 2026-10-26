import axios from 'axios'
import client, { toApiError } from './client'

/**
 * 이미지 업로드 → imageKey
 * 1. 서버에서 S3 업로드 주소(presigned URL)를 받고
 * 2. 브라우저가 S3에 파일을 직접 PUT 한 뒤
 * 3. 받은 imageKey 를 각 API(리뷰 작성 등)에 넘겨요
 * @param purpose  constants/image.js 의 IMAGE_PURPOSE
 */
export const uploadImage = async (file, purpose) => {
  const { imageKey, uploadUrl } = await client.post('/api/images/presigned-url', {
    purpose,
    contentType: file.type,
    fileSize: file.size,
  })

  // S3 주소는 우리 서버가 아니라서 client 대신 axios 를 바로 써요.
  // Content-Type 은 발급 요청과 같아야 S3가 받아줘요 (Content-Length 는 브라우저가 파일 크기로 채움)
  try {
    await axios.put(uploadUrl, file, { headers: { 'Content-Type': file.type } })
  } catch (error) {
    const apiError = toApiError(error)
    apiError.serverMessage = 'IMAGE_UPLOAD_FAILED'
    throw apiError
  }
  return imageKey
}
