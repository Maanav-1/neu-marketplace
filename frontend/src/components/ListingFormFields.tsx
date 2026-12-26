import { Input } from '@/components/ui/input';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { Textarea } from '@/components/ui/textarea';
import { CATEGORIES, CONDITIONS, type Category, type Condition } from '@/lib/listingOptions';
import type { ListingRequest } from '@/types';

const labelClass = 'text-sm font-medium text-gray-700';
const inputClass = 'bg-white border-gray-200 h-10 focus:border-gray-400 focus:ring-0';

interface ListingFormFieldsProps {
  value: ListingRequest;
  onChange: (value: ListingRequest) => void;
}

/** The fields shared by the create and edit forms. */
export default function ListingFormFields({ value, onChange }: ListingFormFieldsProps) {
  return (
    <>
      <div className="grid grid-cols-4 gap-4">
        <div className="col-span-3 space-y-1.5">
          <label htmlFor="title" className={labelClass}>Title</label>
          <Input
            id="title"
            placeholder="What are you selling?"
            className={inputClass}
            value={value.title}
            onChange={(e) => onChange({ ...value, title: e.target.value })}
            required
          />
        </div>
        <div className="space-y-1.5">
          <label htmlFor="price" className={labelClass}>Price</label>
          <div className="relative">
            <span className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-400 text-sm">$</span>
            <Input
              id="price"
              type="number"
              min="0"
              step="0.01"
              className={`${inputClass} pl-7`}
              value={value.price}
              onChange={(e) => onChange({ ...value, price: parseFloat(e.target.value) || 0 })}
              required
            />
          </div>
        </div>
      </div>

      <div className="grid grid-cols-2 gap-4">
        <div className="space-y-1.5">
          <label htmlFor="category" className={labelClass}>Category</label>
          <Select value={value.category} onValueChange={(category) => onChange({ ...value, category: category as Category })}>
            <SelectTrigger id="category">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              {CATEGORIES.map((category) => (
                <SelectItem key={category.value} value={category.value}>{category.label}</SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
        <div className="space-y-1.5">
          <label htmlFor="condition" className={labelClass}>Condition</label>
          <Select value={value.condition} onValueChange={(condition) => onChange({ ...value, condition: condition as Condition })}>
            <SelectTrigger id="condition">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              {CONDITIONS.map((condition) => (
                <SelectItem key={condition.value} value={condition.value}>{condition.label}</SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
      </div>

      <div className="space-y-1.5">
        <label htmlFor="description" className={labelClass}>Description</label>
        <Textarea
          id="description"
          placeholder="Describe your item..."
          value={value.description}
          onChange={(e) => onChange({ ...value, description: e.target.value })}
        />
      </div>
    </>
  );
}
