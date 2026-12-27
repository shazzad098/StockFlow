import type {ComponentProps} from 'react'
import {Slot} from '@radix-ui/react-slot'
import {cva, type VariantProps} from 'class-variance-authority'
import {twMerge} from 'tailwind-merge'

const styles = cva('inline-flex items-center justify-center gap-2 rounded-lg min-h-11 px-4 font-semibold disabled:opacity-60 disabled:cursor-not-allowed',{
  variants:{variant:{
    default:'bg-primary hover:bg-hover text-white',
    outline:'border border-line bg-white hover:bg-canvas',
    ghost:'hover:bg-canvas',
  }},defaultVariants:{variant:'default'}
})
export function Button({asChild,variant,className,...props}:ComponentProps<'button'> &
  VariantProps<typeof styles> & {asChild?:boolean}){
  const Component = asChild ? Slot : 'button'
  return <Component className={twMerge(styles({variant}),className)} {...props}/>
}
