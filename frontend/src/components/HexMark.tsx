export function HexMark({ size = 28 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 32 32" aria-hidden="true" focusable="false">
      <polygon points="16,1.5 29.5,9 29.5,23 16,30.5 2.5,23 2.5,9" fill="#DB0011" />
      <polygon points="16,6.5 25,11.5 25,20.5 16,25.5 7,20.5 7,11.5" fill="#FFFFFF" />
      <polygon points="16,11 21,13.7 21,18.3 16,21 11,18.3 11,13.7" fill="#000000" />
      <polygon points="2.5,9 16,1.5 29.5,9 16,16.5" fill="#DB0011" opacity="0.15" />
    </svg>
  );
}
