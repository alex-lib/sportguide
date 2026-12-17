export default async function preparePhoto(file) {
  const src = URL.createObjectURL(file);
  try {
    const image = new Image();
    image.src = src;
    await image.decode();
    const canvas = document.createElement('canvas');
    const scale = Math.min(1, 1500 / Math.max(image.naturalWidth, image.naturalHeight));
    canvas.width = Math.round(image.naturalWidth * scale);
    canvas.height = Math.round(image.naturalHeight * scale);
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#fff';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.drawImage(image, 0, 0, canvas.width, canvas.height);
    for (const quality of [0.88, 0.72, 0.52]) {
      const photo = await new Promise((resolve) => canvas.toBlob(resolve, 'image/jpeg', quality));
      if (photo && photo.size <= 900000) return photo;
    }
    throw new Error();
  } finally {
    URL.revokeObjectURL(src);
  }
}
