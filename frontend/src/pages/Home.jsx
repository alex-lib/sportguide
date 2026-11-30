import { useNavigate } from 'react-router-dom';
import heroArtwork from '../assets/material-hero-lettering.webp';
import { Page, PageHeader, IconButton, Hero, SectionLabel, Tiles, Tile } from '../ui';

const Home = () => {
  const navigate = useNavigate();

  return (
    <>
      <PageHeader
        eyebrow="Воронеж"
        eyebrowIcon="map-pin"
        title="Привет, чем займёмся?"
        action={<IconButton className="glass-icon" icon="settings" label="Настройки" onClick={() => navigate('/settings')} />}
      />
      <Page>
        <Hero
          artwork={heroArtwork}
          title="Найди тренировку рядом"
          subtitle="События, площадки и партнёры для занятий спортом в одном месте."
        >
          <span>SportGuide</span>
        </Hero>

        <SectionLabel>Быстрый доступ</SectionLabel>
        <Tiles data-tour="tiles">
          <Tile to="/events" icon="calendar" title="События" subtitle={<>Ближайшие<br />спорт-события</>} data-tour="tile-events" />
          <Tile to="/places" icon="map-pin" accent title="Места" subtitle="Площадки и залы" data-tour="tile-places" />
          <Tile to="/joint-trainings" icon="users" title="Тренировки" subtitle="Найти партнёров" data-tour="tile-trainings" />
          <Tile to="/coaches" icon="graduation-cap" accent title="Тренеры" subtitle="Инструкторы рядом с тобой" data-tour="tile-coaches" />
        </Tiles>
      </Page>
    </>
  );
};

export default Home;
