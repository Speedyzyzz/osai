import * as React from "react";
import { cn } from "@/lib/utils";

export interface ButtonProps
  extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: "default" | "outline" | "ghost";
  size?: "default" | "sm" | "icon";
}

const Button = React.forwardRef<HTMLButtonElement, ButtonProps>(
  ({ className, variant = "default", size = "default", type = "button", ...props }, ref) => {
    return (
      <button
        ref={ref}
        type={type}
        className={cn(
          "inline-flex items-center justify-center gap-2 whitespace-nowrap rounded-full text-xs font-semibold transition-all focus-visible:outline-none disabled:pointer-events-none disabled:opacity-50",
          variant === "default" && "bg-[#EAE1CE] text-[#070707] hover:bg-white",
          variant === "outline" && "border border-white/20 bg-black/50 text-[#EAE1CE] hover:border-white/40",
          variant === "ghost" && "bg-transparent text-[#EAE1CE] hover:bg-white/10",
          size === "default" && "px-4 py-2",
          size === "sm" && "px-3 py-1.5 text-[11px]",
          size === "icon" && "h-8 w-8 p-0",
          className,
        )}
        {...props}
      />
    );
  },
);
Button.displayName = "Button";

export { Button };
