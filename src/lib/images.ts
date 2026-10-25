import type { ImageMetadata } from 'astro';

const photos = import.meta.glob<ImageMetadata>('/src/assets/images/*.{jpg,jpeg,png,webp}', {
  eager: true,
  import: 'default',
});

/** Photo de src/assets/images par son nom de fichier ; la build échoue si le fichier manque. */
export function photo(file: string): ImageMetadata {
  const image = photos[`/src/assets/images/${file}`];
  if (!image) throw new Error(`Photo introuvable : src/assets/images/${file}`);
  return image;
}
