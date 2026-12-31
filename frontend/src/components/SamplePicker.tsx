/** One-click sample inputs, so visitors can try a feature without their own documents. */
export function SamplePicker<T extends { id: string; label: string }>({
  label,
  samples,
  onPick,
}: {
  label: string;
  samples: T[];
  onPick: (sample: T) => void;
}) {
  return (
    <div className="flex flex-wrap items-center gap-2 text-xs">
      <span className="text-slate-500">{label}</span>
      {samples.map((sample) => (
        <button
          key={sample.id}
          type="button"
          onClick={() => onPick(sample)}
          className="rounded-full border border-slate-300 px-2.5 py-1 font-medium text-slate-600 hover:border-brand-500 hover:text-brand-700"
        >
          {sample.label}
        </button>
      ))}
    </div>
  );
}
