import { useNavigate } from 'react-router-dom';
import { ChevronRight, Map, MapPin } from 'lucide-react';
import WebApp from '@twa-dev/sdk';
import hero from '../assets/hero-mascot.webp';
import logo from '../assets/sportguide-logo.webp';
import CatalogPhoto from '../components/CatalogPhoto';
import { Advice } from '../components/Assistant';
import { useCatalog } from '../components/useCatalog';
import { SettingsButton } from '../ui/Page';
import { Page, PageHeader, Icon, Hero, sportIconName } from '../ui';
import { SPORT_TYPES } from '../constants/filters';
import { pluralRu } from '../utils/plural';

const moscowDate = (offset = 0) =>
  new Intl.DateTimeFormat('sv-SE', { timeZone: 'Europe/Moscow' }).format(Date.now() + offset * 86400000);
const when = (date) =>
  date === moscowDate()
    ? 'Сегодня'
    : date === moscowDate(1)
      ? 'Завтра'
      : new Date(date + 'T12:00:00').toLocaleDateString('ru-RU', { day: 'numeric', month: 'long' });
const telegram = (url) => {
  try {
    WebApp.openTelegramLink(url);
  } catch {
    window.location.assign(url);
  }
};

function Section({ title, action = 'Все', onClick, map, feed, children, empty }) {
  return (
    <section>
      <div className="head">
        <h2>{title}</h2>
        <button onClick={onClick}>
          {map && <Map size={16} />}
          {action}
          {!map && <ChevronRight size={16} />}
        </button>
      </div>
      {feed.initial ? (
        <p role="status">Загрузка…</p>
      ) : feed.error ? (
        <button onClick={feed.reload}>Не удалось загрузить. Повторить</button>
      ) : feed.list.length ? (
        children
      ) : (
        <p>{empty}</p>
      )}
    </section>
  );
}

export default function Home() {
  const navigate = useNavigate();
  const events = useCatalog('getEvents', { date: moscowDate() }, true, 2);
  const venues = useCatalog('getPlaces', {}, true, 2);
  const trainings = useCatalog('getJointTrainings', {}, true, 1);
  const trainers = useCatalog('getCoaches', {}, true, 1);
  const training = trainings.list[0];
  const coach = trainers.list[0];
  const focus = (path, focusId) => navigate(path, { state: { focusId } });
  return (
    <>
      <PageHeader
        className="brand-header"
        title={
          <span className="wordmark">
            <img src={logo} alt="" />
            SportGuide
          </span>
        }
        action={<SettingsButton />}
      />
      <Page>
        <Hero artwork={hero} title="Найди тренировку рядом" />
        <Advice
          ids={['welcome', 'ai', 'pack']}
          actions={{
            ai: () => telegram('https://t.me/sgvrn_bot?start=training'),
            pack: () => telegram('https://t.me/addstickers/SportGuide'),
          }}
        />
        <div className="dashboard">
          <div className="homegrid">
            <Section
              title="Сегодня"
              action="Все события"
              onClick={() => navigate('/events')}
              feed={events}
              empty="На сегодня событий нет"
            >
              <div className="agenda panel">
                {events.list.map((event) => (
                  <button key={event.id} className="row short" onClick={() => focus('/events', event.id)}>
                    <span className="time">{event.time?.match(/^\d\d:\d\d/)?.[0] || 'время уточняется'}</span>
                    <span className="copy">
                      <strong>{event.name}</strong>
                      <small>{event.placeName}</small>
                    </span>
                    <ChevronRight size={18} className="subtle" />
                  </button>
                ))}
              </div>
            </Section>
            <Section
              title="Залы и площадки"
              action="На карте"
              map
              feed={venues}
              empty="Пока нет мест"
              onClick={() => navigate('/places', { state: { placeMap: { fromHome: true } } })}
            >
              <div className="teasers">
                {venues.list.map((place) => (
                  <button className="place compact" key={place.id} onClick={() => focus('/places', place.id)}>
                    <div className="photo">
                      <CatalogPhoto catalog="places" photoUrl={place.photoUrl} fallback={<Icon name="building-2" />} />
                      <span>{place.placeType}</span>
                    </div>
                    <div className="where">
                      <strong>{place.name}</strong>
                      <small>{place.address}</small>
                    </div>
                  </button>
                ))}
              </div>
            </Section>
            <Section
              title="Ищут компанию"
              onClick={() => navigate('/joint-trainings')}
              feed={trainings}
              empty="Пока нет тренировок"
            >
              {training && (
                <button className="row" onClick={() => focus('/joint-trainings', training.id)}>
                  <span className="badge peach">
                    <Icon name={sportIconName(training.sportType)} size={22} />
                  </span>
                  <span className="copy">
                    <span className="when">
                      {when(training.date)} · {training.time}
                    </span>
                    <strong>{training.title}</strong>
                    <small>{training.placeName}</small>
                  </span>
                  <ChevronRight size={18} className="subtle" />
                </button>
              )}
            </Section>
            <Section title="Тренеры" onClick={() => navigate('/coaches')} feed={trainers} empty="Пока нет тренеров">
              {coach && (
                <button className="coach" onClick={() => navigate('/coaches/' + coach.id)}>
                  <CatalogPhoto catalog="coaches" photoUrl={coach.photoUrl} fallback={<Icon name="user" />} />
                  <span className="copy">
                    <strong>{coach.name}</strong>
                    <span>
                      {coach.sportTypes?.map((x) => SPORT_TYPES.find((s) => s.value === x)?.label || x).join(' · ')}
                    </span>
                    {coach.yearsOfExperience != null && (
                      <small>
                        {coach.yearsOfExperience} {pluralRu(coach.yearsOfExperience, ['год', 'года', 'лет'])} опыта
                      </small>
                    )}
                    {coach.workPlacesNames?.length > 0 && (
                      <small className="location">
                        <MapPin size={14} />
                        {coach.workPlacesNames[0]}
                      </small>
                    )}
                  </span>
                  <ChevronRight size={17} className="subtle" />
                </button>
              )}
            </Section>
          </div>
        </div>
      </Page>
    </>
  );
}
