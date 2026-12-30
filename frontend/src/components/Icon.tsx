export function Icon({ name }: { name: string }) {
  return <img className="feature-icon" src={'/icons/' + name + '.svg'} width={24} height={24} alt="" aria-hidden="true" />
}
