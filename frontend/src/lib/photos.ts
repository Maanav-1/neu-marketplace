export const MAX_PHOTOS = 5;
export const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'];

const MB = 1024 * 1024;
const MAX_PHOTO_SIZE = 5 * MB;
// The server takes 25 MB per request, which includes a little form data around the photos.
const MAX_UPLOAD_SIZE = 25 * MB - 10 * 1024;

/**
 * Adds newly picked files to the ones waiting to be uploaded. Files the server would reject are
 * left out and explained in `problems`. `savedCount` is how many photos the listing already has.
 */
export function addPhotos(current: File[], picked: File[], savedCount = 0) {
  const photos = [...current];
  const problems: string[] = [];

  for (const file of picked) {
    const uploadSize = photos.reduce((total, photo) => total + photo.size, file.size);

    if (savedCount + photos.length >= MAX_PHOTOS) {
      problems.push(`A listing can have up to ${MAX_PHOTOS} photos, so some were not added.`);
      break;
    }
    if (!PHOTO_TYPES.includes(file.type)) {
      problems.push(`${file.name} is not a JPEG, PNG or WebP image.`);
    } else if (file.size === 0) {
      problems.push(`${file.name} is empty.`);
    } else if (file.size > MAX_PHOTO_SIZE) {
      problems.push(`${file.name} is larger than 5 MB.`);
    } else if (uploadSize > MAX_UPLOAD_SIZE) {
      problems.push(`${file.name} would take the upload over 25 MB.`);
    } else {
      photos.push(file);
    }
  }

  return { photos, problems };
}
