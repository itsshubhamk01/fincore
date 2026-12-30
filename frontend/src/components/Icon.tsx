export function Icon({ name }: { name: string }) {
  return <img className="feature-icon" src={import.meta.env.BASE_URL + 'icons/' + name + '.svg'} width={24} height={24} alt="" aria-hidden="true" />
}
