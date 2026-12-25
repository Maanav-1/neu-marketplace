import { useEffect, useRef, useState, type ChangeEvent } from 'react';
import { ImagePlus, X } from 'lucide-react';
import FormAlert from '@/components/FormAlert';
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog';
import { addPhotos, MAX_PHOTOS, PHOTO_TYPES } from '@/lib/photos';
import type { ListingImage } from '@/types';

const tileClass = 'relative aspect-square rounded-lg overflow-hidden border border-gray-200 bg-gray-100';
const removeButtonClass =
  'absolute top-1.5 right-1.5 p-1 bg-white/90 rounded-full hover:bg-white transition-colors disabled:opacity-50';

interface PhotoPickerProps {
  /** Files waiting to be uploaded. */
  photos: File[];
  onChange: (photos: File[]) => void;
  /** Photos the listing already has. Deleting one is confirmed first and happens straight away. */
  savedPhotos?: ListingImage[];
  onDeleteSaved?: (photo: ListingImage) => void;
  hint?: string;
  disabled?: boolean;
}

export default function PhotoPicker({ photos, onChange, savedPhotos = [], onDeleteSaved, hint, disabled }: PhotoPickerProps) {
  const [problems, setProblems] = useState<string[]>([]);

  const handlePick = (e: ChangeEvent<HTMLInputElement>) => {
    const result = addPhotos(photos, Array.from(e.target.files ?? []), savedPhotos.length);
    e.target.value = ''; // Lets the same file be picked again after it was removed
    setProblems(result.problems);
    onChange(result.photos);
  };

  const handleRemove = (index: number) => {
    setProblems([]);
    onChange(photos.filter((_, i) => i !== index));
  };

  return (
    <div className="space-y-3">
      <p className="text-sm font-medium text-gray-700">
        Photos <span className="text-gray-400 font-normal">(up to {MAX_PHOTOS}, JPEG, PNG or WebP, 5 MB each)</span>
      </p>

      <div className="grid grid-cols-5 gap-3">
        {savedPhotos.map((photo, i) => (
          <div key={photo.id} className={tileClass}>
            <img src={photo.imageUrl} className="object-cover w-full h-full" alt={`Saved photo ${i + 1}`} />
            <AlertDialog>
              <AlertDialogTrigger asChild>
                <button type="button" disabled={disabled} aria-label={`Delete saved photo ${i + 1}`} className={removeButtonClass}>
                  <X size={12} className="text-gray-600" />
                </button>
              </AlertDialogTrigger>
              <AlertDialogContent className="bg-white border-gray-200">
                <AlertDialogHeader>
                  <AlertDialogTitle>Delete this photo?</AlertDialogTitle>
                  <AlertDialogDescription>
                    It will be removed from your listing right away. This cannot be undone.
                  </AlertDialogDescription>
                </AlertDialogHeader>
                <AlertDialogFooter>
                  <AlertDialogCancel className="border-gray-200">Cancel</AlertDialogCancel>
                  <AlertDialogAction onClick={() => onDeleteSaved?.(photo)} className="bg-red-600 hover:bg-red-700 text-white">
                    Delete photo
                  </AlertDialogAction>
                </AlertDialogFooter>
              </AlertDialogContent>
            </AlertDialog>
          </div>
        ))}

        {photos.map((file, i) => (
          <div key={i} className={tileClass}>
            <PhotoPreview file={file} />
            {savedPhotos.length > 0 && (
              <span className="absolute bottom-1.5 left-1.5 px-1.5 py-0.5 text-xs bg-white/90 text-gray-700 rounded">New</span>
            )}
            <button
              type="button"
              disabled={disabled}
              onClick={() => handleRemove(i)}
              aria-label={`Remove ${file.name}`}
              className={removeButtonClass}
            >
              <X size={12} className="text-gray-600" />
            </button>
          </div>
        ))}

        {savedPhotos.length + photos.length < MAX_PHOTOS && (
          <label className="relative aspect-square flex flex-col items-center justify-center border border-dashed border-gray-300 rounded-lg hover:border-gray-400 hover:bg-gray-50 focus-within:border-gray-400 cursor-pointer transition-all">
            <ImagePlus className="text-gray-400 mb-1" size={20} />
            <span className="text-xs text-gray-500">Add</span>
            <input
              type="file"
              multiple
              accept={PHOTO_TYPES.join(',')}
              aria-label="Add photos"
              disabled={disabled}
              onChange={handlePick}
              className="sr-only"
            />
          </label>
        )}
      </div>

      {hint && <p className="text-xs text-gray-500">{hint}</p>}
      <FormAlert>{problems.join(' ')}</FormAlert>
    </div>
  );
}

function PhotoPreview({ file }: { file: File }) {
  const imageRef = useRef<HTMLImageElement>(null);

  useEffect(() => {
    const url = URL.createObjectURL(file);
    if (imageRef.current) imageRef.current.src = url;
    return () => URL.revokeObjectURL(url);
  }, [file]);

  return <img ref={imageRef} className="object-cover w-full h-full" alt={file.name} />;
}
