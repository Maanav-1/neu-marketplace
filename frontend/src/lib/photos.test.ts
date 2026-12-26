import { describe, expect, it } from 'vitest';
import { addPhotos } from '@/lib/photos';
import { photoFile } from '@/test/fixtures';

const MB = 1024 * 1024;

describe('addPhotos', () => {
  it('accepts JPEG, PNG and WebP photos of up to 5 MB', () => {
    const picked = [photoFile('a.jpg', 'image/jpeg', 5 * MB), photoFile('b.png', 'image/png'), photoFile('c.webp', 'image/webp')];
    expect(addPhotos([], picked)).toEqual({ photos: picked, problems: [] });
  });

  it('leaves out files the server would reject and says why', () => {
    const good = photoFile('good.jpg');
    const { photos, problems } = addPhotos(
      [],
      [photoFile('clip.gif', 'image/gif'), photoFile('huge.jpg', 'image/jpeg', 5 * MB + 1), photoFile('empty.jpg', 'image/jpeg', 0), good],
    );

    expect(photos).toEqual([good]);
    expect(problems).toEqual([
      'clip.gif is not a JPEG, PNG or WebP image.',
      'huge.jpg is larger than 5 MB.',
      'empty.jpg is empty.',
    ]);
  });

  it('counts the photos a listing already has towards the limit of 5', () => {
    const { photos, problems } = addPhotos([photoFile('a.jpg')], [photoFile('b.jpg'), photoFile('c.jpg')], 3);

    expect(photos.map(({ name }) => name)).toEqual(['a.jpg', 'b.jpg']);
    expect(problems).toHaveLength(1);
  });

  it('keeps one upload within the 25 MB the server accepts', () => {
    const picked = ['a', 'b', 'c', 'd', 'e'].map((name) => photoFile(`${name}.jpg`, 'image/jpeg', 5 * MB));
    expect(addPhotos([], picked).photos).toHaveLength(4);
  });
});
