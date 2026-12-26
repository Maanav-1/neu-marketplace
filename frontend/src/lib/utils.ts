import { clsx, type ClassValue } from "clsx"
import { twMerge } from "tailwind-merge"

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}

/** Whole dollars stay short ("$25"), anything else shows both cent digits ("$25.50"). */
export function formatPrice(price: number) {
  return `$${Number.isInteger(price) ? price : price.toFixed(2)}`
}
